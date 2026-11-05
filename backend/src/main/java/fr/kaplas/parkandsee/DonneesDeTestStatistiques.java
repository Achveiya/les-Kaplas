package fr.kaplas.parkandsee;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * Jira US13 - Historique de stationnements et d'infractions des 30 derniers jours (profil "seed"), pour que le
 * tableau de bord analytique du gestionnaire ait de la demande et des infractions à montrer dès le démarrage.
 * L'occupation, elle, vient des relevés simulés par {@link DonneesDeTestOccupation} (US12).
 *
 * <p>Chaque parking a son propre rythme, pour que les pics d'affluence se lisent sur les graphiques :</p>
 * <ul>
 *   <li>Gare Centrale : pendulaires. Arrivées entre 6 h et 9 h en semaine, pour la journée, et un second flux en fin
 *       d'après-midi ; plus calme le week-end.</li>
 *   <li>Hôtel de Ville : démarches. Arrivées aux heures d'ouverture (9 h - 17 h), pour une à deux heures ; le samedi
 *       matin ; presque rien le dimanche.</li>
 *   <li>Cité Descartes : campus. Arrivées le matin en semaine pour plusieurs heures ; quasi vide le week-end.</li>
 * </ul>
 *
 * <p>Les stationnements générés sont terminés (sortie réelle connue) et finissent au moins 90 minutes avant le
 * démarrage : ils ne changent rien à l'état actuel des places ni aux véhicules à contrôler (US10, US11). Environ
 * 2,5 % donnent lieu à une infraction, toujours relevée avant aujourd'hui : l'accueil de l'agent (infractions du jour) et les
 * exemples récents de l'historique (US14) restent ceux de {@link DonneesDeTest}. Les plaques commencent par W
 * (WA-100-AA...) pour ne pas se confondre avec les plaques de démonstration.</p>
 *
 * <p>Le tirage est fait avec une graine fixe : les mêmes données à chaque démarrage, à la date près.</p>
 */
@Component
@Profile("seed")
public class DonneesDeTestStatistiques {

    private static final Logger log = LoggerFactory.getLogger(DonneesDeTestStatistiques.class);

    /** Jours d'historique, aujourd'hui compris. */
    static final int JOURS_HISTORIQUE = 30;
    private static final int NOMBRE_VEHICULES = 150;
    private static final String EMAIL_AGENT = "sami.durand@example.com";
    private static final double TAUX_INFRACTION = 0.025;
    /** Un stationnement généré finit au plus tard 90 minutes avant le démarrage (voir la description de la classe). */
    private static final int MARGE_MINUTES = 90;

    /** Numéro des avis simulés, propre à ce jeu de données (8xxxxx) pour ne pas croiser ceux de DonneesDeTest. */
    private int numeroAvis;

    private final ZoneRepository zoneRepository;
    private final PlaceRepository placeRepository;
    private final VehiculeRepository vehiculeRepository;
    private final StationnementRepository stationnementRepository;
    private final InfractionRepository infractionRepository;
    private final UtilisateurRepository utilisateurRepository;

    public DonneesDeTestStatistiques(ZoneRepository zoneRepository, PlaceRepository placeRepository,
                                     VehiculeRepository vehiculeRepository,
                                     StationnementRepository stationnementRepository,
                                     InfractionRepository infractionRepository,
                                     UtilisateurRepository utilisateurRepository) {
        this.zoneRepository = zoneRepository;
        this.placeRepository = placeRepository;
        this.vehiculeRepository = vehiculeRepository;
        this.stationnementRepository = stationnementRepository;
        this.infractionRepository = infractionRepository;
        this.utilisateurRepository = utilisateurRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void charger() {
        if (vehiculeRepository.findByImmatriculation(plaque(0)).isPresent()) {
            return;
        }
        Optional<Utilisateur> agent = utilisateurRepository.findByEmailIgnoreCase(EMAIL_AGENT);
        if (agent.isEmpty()) {
            return;
        }
        Random hasard = new Random(2026);
        List<Vehicule> vehicules = new ArrayList<>();
        for (int i = 0; i < NOMBRE_VEHICULES; i++) {
            TypeVehicule type = i % 15 == 0 ? TypeVehicule.UTILITAIRE : i % 11 == 0 ? TypeVehicule.MOTO : TypeVehicule.VOITURE;
            vehicules.add(new Vehicule(plaque(i), type, null));
        }
        vehiculeRepository.saveAll(vehicules);

        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        LocalDateTime limite = maintenant.minusMinutes(MARGE_MINUTES);
        LocalDate aujourdHui = maintenant.toLocalDate();
        List<Stationnement> stationnements = new ArrayList<>();
        List<Infraction> infractions = new ArrayList<>();

        for (Zone zone : zoneRepository.trouverAvecParking(null)) {
            Rythme rythme = Rythme.pour(zone.getParking().getNom());
            List<Place> places = placeRepository.findByZoneIdOrderByNumeroAsc(zone.getId()).stream()
                    .filter(place -> place.getStatut() != StatutPlace.HORS_SERVICE)
                    .toList();
            if (places.isEmpty()) continue;
            LocalDateTime[] libreA = new LocalDateTime[places.size()];

            for (LocalDate jour = aujourdHui.minusDays(JOURS_HISTORIQUE - 1L); !jour.isAfter(aujourdHui);
                 jour = jour.plusDays(1)) {
                for (int heure = 0; heure < 24; heure++) {
                    int arrivees = poisson(hasard, places.size() * rythme.arrivees(jour.getDayOfWeek(), heure));
                    for (int k = 0; k < arrivees; k++) {
                        LocalDateTime debut = jour.atTime(heure, hasard.nextInt(60));
                        LocalDateTime fin = debut.plusMinutes(rythme.dureeMinutes(hasard, jour.getDayOfWeek(), heure));
                        if (fin.isAfter(limite)) continue;
                        int rang = placeLibre(libreA, debut, hasard);
                        if (rang < 0) continue; // Parking plein : le conducteur repart.

                        Vehicule vehicule = vehicules.get(hasard.nextInt(vehicules.size()));
                        Stationnement stationnement = new Stationnement(vehicule, places.get(rang), null, debut, fin);
                        stationnement.setStatut(StatutStationnement.TERMINE);
                        stationnement.setFinReelle(fin);
                        stationnements.add(stationnement);

                        boolean avantAujourdHui = fin.plusHours(2).isBefore(aujourdHui.atStartOfDay());
                        if (avantAujourdHui && hasard.nextDouble() < TAUX_INFRACTION) {
                            infractions.add(infraction(hasard, stationnement, zone, agent.get(), vehicules));
                        }
                        libreA[rang] = stationnement.getFinReelle().plusMinutes(5);
                    }
                }
            }
        }
        stationnementRepository.saveAll(stationnements);
        infractionRepository.saveAll(infractions);
        log.info("Données de test chargées : historique de {} stationnements et {} infractions sur {} jours "
                + "(tableau de bord analytique)", stationnements.size(), infractions.size(), JOURS_HISTORIQUE);
    }

    /**
     * Une infraction rattachée au stationnement tiré. La moitié sont des dépassements : le véhicule est verbalisé un
     * peu après la fin payée, puis repart (sa sortie réelle est repoussée d'autant). Les autres motifs visent un autre
     * véhicule, relevé dans la même zone le même jour.
     */
    private Infraction infraction(Random hasard, Stationnement stationnement, Zone zone, Utilisateur agent,
                                  List<Vehicule> vehicules) {
        double tirage = hasard.nextDouble();
        Infraction infraction;
        if (tirage < 0.5) {
            LocalDateTime constat = stationnement.getFinPrevue().plusMinutes(10 + hasard.nextInt(40));
            stationnement.setFinReelle(constat.plusMinutes(10 + hasard.nextInt(20)));
            infraction = new Infraction(stationnement.getVehicule().getImmatriculation(), stationnement.getVehicule(),
                    zone, stationnement.getPlace(), stationnement, agent, MotifInfraction.STATIONNEMENT_EXPIRE, constat);
        } else {
            MotifInfraction motif = tirage < 0.8 ? MotifInfraction.AUCUN_STATIONNEMENT
                    : tirage < 0.92 ? MotifInfraction.STATIONNEMENT_GENANT : MotifInfraction.PLACE_NON_AUTORISEE;
            Vehicule vehicule = vehicules.get(hasard.nextInt(vehicules.size()));
            LocalDateTime constat = stationnement.getDebut().plusMinutes(hasard.nextInt(60));
            infraction = new Infraction(vehicule.getImmatriculation(), vehicule, zone, null, null, agent, motif, constat);
        }
        boolean pmr = infraction.getMotif() == MotifInfraction.PLACE_NON_AUTORISEE;
        infraction.setMontant(new BigDecimal(pmr ? "135.00" : "35.00"));
        double suite = hasard.nextDouble();
        infraction.setStatut(suite < 0.55 ? StatutInfraction.PAYEE : suite < 0.85 ? StatutInfraction.EMISE
                : suite < 0.95 ? StatutInfraction.CONTESTEE : StatutInfraction.ANNULEE);
        // Déjà acceptée par l'API de verbalisation à distance (US13 du code), comme les infractions de DonneesDeTest.
        infraction.nouvelleTentative(infraction.getDateInfraction().plusSeconds(2));
        infraction.marquerTransmise(String.format("SIMU-AVIS-%d-8%05d", infraction.getDateInfraction().getYear(),
                ++numeroAvis));
        return infraction;
    }

    /** Rang d'une place libre à {@code debut}, en commençant par une place au hasard ; -1 si toutes sont prises. */
    private static int placeLibre(LocalDateTime[] libreA, LocalDateTime debut, Random hasard) {
        int depart = hasard.nextInt(libreA.length);
        for (int i = 0; i < libreA.length; i++) {
            int rang = (depart + i) % libreA.length;
            if (libreA[rang] == null || !libreA[rang].isAfter(debut)) return rang;
        }
        return -1;
    }

    /** Tirage de Poisson (méthode de Knuth) : le nombre d'arrivées d'une heure, de moyenne {@code moyenne}. */
    private static int poisson(Random hasard, double moyenne) {
        if (moyenne <= 0) return 0;
        double seuil = Math.exp(-moyenne);
        double produit = hasard.nextDouble();
        int n = 0;
        while (produit > seuil) {
            n++;
            produit *= hasard.nextDouble();
        }
        return n;
    }

    /** WA-100-AA, WB-101-AH... : plaques au format SIV, toutes différentes et toutes commençant par W. */
    static String plaque(int i) {
        return String.format("W%c-%03d-%c%c", (char) ('A' + i % 26), 100 + i, (char) ('A' + (i * 7) % 26),
                (char) ('A' + (i * 3 + i / 26) % 26));
    }

    /** Rythme d'un parking : arrivées par place et par heure, et durée des stationnements. */
    private enum Rythme {
        PENDULAIRES, DEMARCHES, CAMPUS;

        static Rythme pour(String nomParking) {
            if (nomParking.contains("Gare")) return PENDULAIRES;
            if (nomParking.contains("Descartes")) return CAMPUS;
            return DEMARCHES;
        }

        /** Nombre moyen d'arrivées par place pendant l'heure {@code heure} du jour {@code jour}. */
        double arrivees(DayOfWeek jour, int heure) {
            boolean semaine = jour.getValue() <= 5;
            return switch (this) {
                case PENDULAIRES -> semaine
                        ? heure >= 6 && heure < 9 ? 0.30 : heure >= 9 && heure < 16 ? 0.07
                        : heure >= 16 && heure < 19 ? 0.14 : heure >= 19 && heure < 23 ? 0.05 : 0.01
                        : heure >= 10 && heure < 19 ? 0.07 : heure >= 7 && heure < 23 ? 0.03 : 0.005;
                case DEMARCHES -> jour == DayOfWeek.SUNDAY ? (heure >= 10 && heure < 18 ? 0.02 : 0)
                        : jour == DayOfWeek.SATURDAY ? (heure >= 9 && heure < 13 ? 0.16 : heure >= 13 && heure < 18 ? 0.04 : 0)
                        : heure >= 9 && heure < 12 ? 0.20 : heure >= 12 && heure < 14 ? 0.12
                        : heure >= 14 && heure < 17 ? 0.17 : heure >= 7 && heure < 20 ? 0.03 : 0.003;
                case CAMPUS -> semaine
                        ? heure >= 7 && heure < 10 ? 0.28 : heure >= 10 && heure < 14 ? 0.09
                        : heure >= 14 && heure < 17 ? 0.04 : heure >= 17 && heure < 21 ? 0.01 : 0.002
                        : heure >= 9 && heure < 18 ? 0.015 : 0;
            };
        }

        /** Durée d'un stationnement qui commence à {@code heure}, en minutes (au moins 20). */
        long dureeMinutes(Random hasard, DayOfWeek jour, int heure) {
            boolean semaine = jour.getValue() <= 5;
            double minutes = switch (this) {
                case PENDULAIRES -> semaine && heure >= 6 && heure < 9
                        ? 480 + hasard.nextGaussian() * 90       // journée de travail
                        : 90 + hasard.nextDouble() * 150;
                case DEMARCHES -> 35 + hasard.nextDouble() * 85;
                case CAMPUS -> semaine && heure < 10
                        ? 300 + hasard.nextGaussian() * 80       // journée de cours
                        : 60 + hasard.nextDouble() * 120;
            };
            return Math.max(20, Math.round(minutes));
        }
    }
}
