package fr.kaplas.parkandsee;

import fr.kaplas.parkandsee.domain.ChangementStatutPlace;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.ReleveOccupation;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReleveOccupationRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * US12 - Historique d'occupation du jeu de données de démo (profil "seed") : la base en mémoire est recréée à chaque
 * démarrage, l'historisation n'aurait donc rien à montrer. Ce jeu simule les 30 derniers jours, un relevé par zone et
 * par quart d'heure, comme le ferait {@code HistorisationOccupation}.
 *
 * Chaque parking suit un profil horaire plausible : la gare se remplit avec les trajets domicile-travail en semaine,
 * l'hôtel de ville aux heures d'ouverture et le samedi matin (marché), la Cité Descartes avec les cours en semaine.
 * La demande progresse légèrement sur la période, avec un peu de bruit (tirage fixe : la démo est reproductible).
 *
 * L'historique de chaque place est simulé en même temps : à chaque quart d'heure, des véhicules partent et arrivent
 * pour suivre le taux de la zone, et chaque arrivée ou départ est un {@link ChangementStatutPlace}. Les relevés sont
 * comptés sur ces places : les deux historiques concordent. Les places PMR, électriques et motos sont moins prises,
 * et la durée des stationnements dépend du parking (une journée de travail à la gare, une démarche à la mairie).
 * Pour finir, chaque place rejoint son statut actuel : l'historique d'une place se termine sur ce que montre le plan.
 *
 * Chargé une fois l'application prête, après {@link DonneesDeTest} dont il reprend les zones et leurs places.
 */
@Component
@Profile("seed")
public class DonneesDeTestOccupation {

    private static final Logger log = LoggerFactory.getLogger(DonneesDeTestOccupation.class);

    static final int JOURS = 30;
    private static final int PAS_MINUTES = 15;
    /** Probabilité qu'un véhicule stationné parte dans le quart d'heure : environ 8 h à la gare, 1 h 30 à la mairie. */
    private static final double DEPART_GARE = 0.03;
    private static final double DEPART_HOTEL_DE_VILLE = 0.15;
    private static final double DEPART_CAMPUS = 0.08;

    /** Taux d'occupation (%) de chaque heure, de 0 h à 23 h : semaine, samedi, dimanche. */
    private static final int[][] GARE = {
            {8, 6, 5, 5, 6, 15, 40, 72, 88, 90, 90, 88, 85, 86, 88, 88, 86, 78, 55, 35, 25, 18, 12, 10},
            {8, 6, 5, 5, 5, 6, 10, 18, 28, 38, 45, 50, 52, 52, 50, 48, 45, 40, 32, 25, 20, 15, 12, 10},
            {8, 6, 5, 5, 5, 5, 7, 10, 15, 22, 28, 32, 35, 35, 33, 30, 28, 25, 20, 16, 12, 10, 9, 8}};
    private static final int[][] HOTEL_DE_VILLE = {
            {4, 3, 3, 3, 3, 4, 8, 20, 48, 70, 74, 68, 55, 60, 72, 74, 66, 48, 30, 18, 12, 8, 6, 5},
            {4, 3, 3, 3, 3, 4, 6, 15, 45, 75, 85, 85, 70, 50, 45, 42, 38, 30, 20, 14, 10, 7, 5, 4},
            {4, 3, 3, 3, 3, 3, 4, 6, 10, 14, 18, 20, 18, 15, 14, 12, 10, 9, 8, 7, 6, 5, 4, 4}};
    private static final int[][] CAMPUS = {
            {5, 4, 4, 4, 4, 5, 10, 35, 70, 82, 85, 84, 75, 80, 84, 82, 72, 50, 28, 15, 10, 8, 6, 5},
            {5, 4, 4, 4, 4, 4, 5, 6, 8, 10, 12, 13, 13, 12, 12, 11, 10, 9, 8, 7, 6, 6, 5, 5},
            {5, 4, 4, 4, 4, 4, 5, 6, 8, 10, 12, 13, 13, 12, 12, 11, 10, 9, 8, 7, 6, 6, 5, 5}};

    private final ReleveOccupationRepository releveRepository;
    private final ZoneRepository zoneRepository;
    private final PlaceRepository placeRepository;
    private final EntityManager entityManager;

    public DonneesDeTestOccupation(ReleveOccupationRepository releveRepository, ZoneRepository zoneRepository,
                                   PlaceRepository placeRepository, EntityManager entityManager) {
        this.releveRepository = releveRepository;
        this.zoneRepository = zoneRepository;
        this.placeRepository = placeRepository;
        this.entityManager = entityManager;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void charger() {
        if (releveRepository.count() > 0) {
            return;
        }
        List<Zone> zones = zoneRepository.trouverAvecParking(null);
        Random hasard = new Random(20);
        Random hasardPlaces = new Random(21);

        // Du premier quart d'heure d'il y a 30 jours au dernier quart d'heure écoulé.
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        LocalDateTime fin = maintenant.withMinute(maintenant.getMinute() / PAS_MINUTES * PAS_MINUTES);
        LocalDateTime debut = fin.minusDays(JOURS);
        List<ZoneSimulee> simulees = new ArrayList<>();
        for (Zone zone : zones) {
            simulees.add(new ZoneSimulee(zone, placeRepository.findByZoneIdOrderByNumeroAsc(zone.getId()), hasardPlaces));
        }
        long releves = 0;
        int passages = 0;
        for (LocalDateTime instant = debut; !instant.isAfter(fin); instant = instant.plusMinutes(PAS_MINUTES)) {
            double progression = (double) ChronoUnit.MINUTES.between(debut, instant) / (JOURS * 24 * 60);
            for (ZoneSimulee simulee : simulees) {
                Zone zone = simulee.zone;
                int enService = simulee.enService.size();
                // La demande progresse de 8 % sur la période ; le bruit est de plus ou moins 4 points.
                double taux = taux(profil(zone.getParking().getNom()), instant) * (0.92 + 0.08 * progression)
                        + (hasard.nextDouble() - 0.5) * 8;
                int prises = (int) Math.round(Math.max(0, Math.min(100, taux)) / 100 * enService);
                int reservees = instant.getHour() >= 7 && instant.getHour() < 20 ? (int) Math.round(prises * 0.06) : 0;
                if (instant.equals(debut)) {
                    simulee.demarrer(instant, prises - reservees, reservees);
                } else {
                    simulee.avancer(instant, prises - reservees, reservees, depart(zone.getParking().getNom()));
                }
                entityManager.persist(new ReleveOccupation(zone, instant, simulee.nombre(StatutPlace.LIBRE),
                        simulee.nombre(StatutPlace.OCCUPEE), simulee.nombre(StatutPlace.RESERVEE),
                        simulee.horsService.size()));
                releves++;
            }
            // Les relevés ne restent pas en mémoire : plusieurs milliers sont créés.
            if (++passages % 200 == 0) {
                entityManager.flush();
                entityManager.clear();
            }
        }
        // Chaque place rejoint son statut actuel, entre le dernier relevé et maintenant.
        long secondes = ChronoUnit.SECONDS.between(fin, maintenant);
        for (ZoneSimulee simulee : simulees) {
            simulee.rejoindreStatutActuel(fin, secondes);
        }
        long changements = simulees.stream().mapToLong(simulee -> simulee.changements).sum();
        log.info("Données de test chargées : {} relevés d'occupation et {} changements de statut de place sur {} jours",
                releves, changements, JOURS);
    }

    private static double depart(String parking) {
        if (parking.contains("Gare")) return DEPART_GARE;
        if (parking.contains("Descartes")) return DEPART_CAMPUS;
        return DEPART_HOTEL_DE_VILLE;
    }

    private static int[][] profil(String parking) {
        if (parking.contains("Gare")) return GARE;
        if (parking.contains("Descartes")) return CAMPUS;
        return HOTEL_DE_VILLE;
    }

    /** Le taux du profil à cet instant, interpolé entre deux heures pleines. */
    private static double taux(int[][] profil, LocalDateTime instant) {
        int[] jour = instant.getDayOfWeek() == DayOfWeek.SATURDAY ? profil[1]
                : instant.getDayOfWeek() == DayOfWeek.SUNDAY ? profil[2] : profil[0];
        int heure = instant.getHour();
        double fraction = instant.getMinute() / 60.0;
        // Après 23 h, on rejoint le minuit suivant (même jour type : la différence est négligeable la nuit).
        return jour[heure] + (jour[(heure + 1) % 24] - jour[heure]) * fraction;
    }

    /**
     * Le statut simulé de chaque place d'une zone. À chaque quart d'heure, les départs ont lieu dans la première
     * moitié du quart d'heure et les arrivées dans la seconde : une place libérée peut être reprise aussitôt, et ses
     * changements restent dans l'ordre. Le relevé, pris à la fin du quart d'heure, compte ces statuts.
     */
    private final class ZoneSimulee {
        private final Zone zone;
        private final List<Place> enService = new ArrayList<>();
        private final List<Place> horsService = new ArrayList<>();
        private final Map<Place, StatutPlace> statuts = new HashMap<>();
        private final Random hasard;
        private long changements;

        ZoneSimulee(Zone zone, List<Place> places, Random hasard) {
            this.zone = zone;
            this.hasard = hasard;
            for (Place place : places) {
                (place.getStatut() == StatutPlace.HORS_SERVICE ? horsService : enService).add(place);
            }
        }

        /** Premier relevé : chaque place reçoit son statut de départ, à cet instant. */
        void demarrer(LocalDateTime instant, int occupees, int reservees) {
            enService.forEach(place -> statuts.put(place, StatutPlace.LIBRE));
            for (int i = 0; i < occupees; i++) statuts.put(choisirLibre(Set.of()), StatutPlace.OCCUPEE);
            for (int i = 0; i < reservees; i++) statuts.put(choisirLibre(Set.of()), StatutPlace.RESERVEE);
            statuts.forEach((place, statut) -> enregistrer(place, instant, statut));
            horsService.forEach(place -> enregistrer(place, instant, StatutPlace.HORS_SERVICE));
        }

        /** Le quart d'heure qui se termine à {@code instant} : départs, puis arrivées, jusqu'au nombre visé. */
        void avancer(LocalDateTime instant, int occupees, int reservees, double probabiliteDepart) {
            LocalDateTime debut = instant.minusMinutes(PAS_MINUTES);
            Set<Place> parties = new HashSet<>();
            // Réservations en trop : le conducteur arrive (s'il manque des véhicules) ou la réservation se termine.
            while (nombre(StatutPlace.RESERVEE) > reservees) {
                Place place = choisir(StatutPlace.RESERVEE, Set.of());
                changer(place, nombre(StatutPlace.OCCUPEE) < occupees ? StatutPlace.OCCUPEE : StatutPlace.LIBRE,
                        debut, 0);
                parties.add(place);
            }
            for (Place place : places(StatutPlace.OCCUPEE)) {
                if (!parties.contains(place) && hasard.nextDouble() < probabiliteDepart) {
                    changer(place, StatutPlace.LIBRE, debut, 0);
                    parties.add(place);
                }
            }
            while (nombre(StatutPlace.OCCUPEE) > occupees) {
                Place place = choisir(StatutPlace.OCCUPEE, parties);
                if (place == null) break;
                changer(place, StatutPlace.LIBRE, debut, 0);
                parties.add(place);
            }
            Set<Place> arrivees = new HashSet<>();
            while (nombre(StatutPlace.OCCUPEE) < occupees) {
                Place place = choisirLibre(arrivees);
                if (place == null) break;
                changer(place, StatutPlace.OCCUPEE, debut, 1);
                arrivees.add(place);
            }
            while (nombre(StatutPlace.RESERVEE) < reservees) {
                Place place = choisirLibre(arrivees);
                if (place == null) break;
                changer(place, StatutPlace.RESERVEE, debut, 1);
                arrivees.add(place);
            }
        }

        /** Dernier changement de chaque place : son statut actuel, à un instant pris entre {@code fin} et maintenant. */
        void rejoindreStatutActuel(LocalDateTime fin, long secondes) {
            for (Place place : enService) {
                if (statuts.get(place) != place.getStatut()) {
                    enregistrer(place, fin.plusSeconds(secondes > 0 ? hasard.nextLong(secondes) : 0), place.getStatut());
                }
            }
        }

        int nombre(StatutPlace statut) {
            return (int) statuts.values().stream().filter(s -> s == statut).count();
        }

        private List<Place> places(StatutPlace statut) {
            return enService.stream().filter(place -> statuts.get(place) == statut).toList();
        }

        /** Une place de ce statut au hasard, hors {@code exclues} ; null s'il n'y en a pas. */
        private Place choisir(StatutPlace statut, Set<Place> exclues) {
            List<Place> candidates = places(statut).stream().filter(place -> !exclues.contains(place)).toList();
            return candidates.isEmpty() ? null : candidates.get(hasard.nextInt(candidates.size()));
        }

        /** Une place libre, les places standard d'abord : les PMR, électriques et motos sont moins demandées. */
        private Place choisirLibre(Set<Place> exclues) {
            List<Place> libres = places(StatutPlace.LIBRE).stream().filter(place -> !exclues.contains(place)).toList();
            double total = libres.stream().mapToDouble(ZoneSimulee::poids).sum();
            double tirage = hasard.nextDouble() * total;
            for (Place place : libres) {
                tirage -= poids(place);
                if (tirage < 0) return place;
            }
            return libres.isEmpty() ? null : libres.get(libres.size() - 1);
        }

        private static double poids(Place place) {
            return place.getType() == TypePlace.PMR ? 0.25 : place.getType() == TypePlace.MOTO ? 0.3
                    : place.getType() == TypePlace.ELECTRIQUE ? 0.6 : 1;
        }

        /** Change le statut dans la moitié {@code moitie} (0 ou 1) du quart d'heure qui commence à {@code debut}. */
        private void changer(Place place, StatutPlace statut, LocalDateTime debut, int moitie) {
            int demiQuart = PAS_MINUTES * 60 / 2;
            statuts.put(place, statut);
            enregistrer(place, debut.plusSeconds(moitie * demiQuart + hasard.nextInt(demiQuart)), statut);
        }

        private void enregistrer(Place place, LocalDateTime date, StatutPlace statut) {
            entityManager.persist(new ChangementStatutPlace(place, date, statut));
            changements++;
        }
    }
}
