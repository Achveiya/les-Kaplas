package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.CompteurStatutPlaces;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.repository.OccupationReleve;
import fr.kaplas.parkandsee.repository.OccupationZone;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReleveOccupationRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto.Heure;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto.Indicateurs;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto.Jour;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto.JourSemaine;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto.Motif;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto.ParkingAnalyse;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto.Periode;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto.Pic;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Jira US13 - Tableau de bord analytique du gestionnaire : comprendre la demande de stationnement sur une période.
 *
 * <p>Indicateurs agrégés : taux d'occupation moyen, pics d'affluence (le relevé le plus chargé de la période, l'heure
 * de pointe de la journée, le profil par heure et par jour de la semaine) et taux d'infractions (infractions pour
 * 100 stationnements). Tout est calculé à la lecture : il n'y a pas de table de statistiques à tenir à jour.</p>
 *
 * <p>L'occupation vient des relevés historisés tous les quarts d'heure (US12, {@code ReleveOccupation}), avec la même
 * règle que le suivi de l'occupation : places occupées ou réservées, rapportées aux places en service. Le taux moyen
 * et le pic sont donc les mêmes que sur l'écran « Occupation » pour le même parking et la même période. Les profils
 * (par heure, par jour de la semaine, par jour, par zone) regroupent les relevés de la même façon.</p>
 *
 * <p>La demande (nombre et durée des stationnements) vient des stationnements commencés pendant la période, et le taux
 * d'infractions des infractions relevées pendant la période, hors annulées. L'analyse s'arrête à l'heure actuelle :
 * une période qui finit aujourd'hui n'est pas diluée par les heures à venir.</p>
 */
@Service
@Transactional(readOnly = true)
public class StatistiquesService {

    /** Période analysée sans dates : les 7 derniers jours, aujourd'hui compris. */
    static final int JOURS_PAR_DEFAUT = 7;
    /** Période la plus longue acceptée (une année bissextile). */
    static final int JOURS_MAX = 366;

    /** Intervalle entre deux relevés de l'historisation (US12) : durée représentée par le relevé du pic. */
    private static final int MINUTES_PAR_RELEVE = 15;
    private static final Locale FRANCAIS = Locale.FRENCH;

    private final StationnementRepository stationnementRepository;
    private final InfractionRepository infractionRepository;
    private final PlaceRepository placeRepository;
    private final ZoneRepository zoneRepository;
    private final ParkingRepository parkingRepository;
    private final ReleveOccupationRepository releveRepository;

    public StatistiquesService(StationnementRepository stationnementRepository,
                               InfractionRepository infractionRepository, PlaceRepository placeRepository,
                               ZoneRepository zoneRepository, ParkingRepository parkingRepository,
                               ReleveOccupationRepository releveRepository) {
        this.stationnementRepository = stationnementRepository;
        this.infractionRepository = infractionRepository;
        this.placeRepository = placeRepository;
        this.zoneRepository = zoneRepository;
        this.parkingRepository = parkingRepository;
        this.releveRepository = releveRepository;
    }

    /** Le tableau de bord calculé maintenant. Voir {@link #tableauDeBord(String, String, Long, LocalDateTime)}. */
    public TableauDeBordAnalytiqueDto tableauDeBord(String du, String au, Long parkingId) {
        return tableauDeBord(du, au, parkingId, LocalDateTime.now());
    }

    /**
     * Le tableau de bord de la période [du, au] (jours inclus, format AAAA-MM-JJ), pour un parking ou pour tous.
     * Sans {@code au} : aujourd'hui ; sans {@code du} : les 7 jours qui finissent à {@code au}.
     *
     * @throws StatistiquesException 400 PERIODE_INVALIDE (format, du après au, période qui commence dans le futur ou
     *                               de plus de 366 jours), 404 PARKING_INCONNU
     */
    public TableauDeBordAnalytiqueDto tableauDeBord(String du, String au, Long parkingId, LocalDateTime maintenant) {
        maintenant = maintenant.truncatedTo(ChronoUnit.SECONDS);
        LocalDate aujourdHui = maintenant.toLocalDate();
        LocalDate dernierJour = jour(au, "au");
        LocalDate premierJour = jour(du, "du");
        if (dernierJour == null) {
            dernierJour = premierJour != null && premierJour.isAfter(aujourdHui) ? premierJour : aujourdHui;
        }
        if (premierJour == null) premierJour = dernierJour.minusDays(JOURS_PAR_DEFAUT - 1L);
        verifierPeriode(premierJour, dernierJour, aujourdHui);

        Parking parking = null;
        if (parkingId != null) {
            parking = parkingRepository.findById(parkingId)
                    .orElseThrow(() -> new StatistiquesException(HttpStatus.NOT_FOUND, "PARKING_INCONNU",
                            "Parking introuvable : " + parkingId + "."));
        }

        LocalDateTime debut = premierJour.atStartOfDay();
        LocalDateTime finDemandee = dernierJour.plusDays(1).atStartOfDay();
        LocalDateTime fin = finDemandee.isAfter(maintenant) ? maintenant : finDemandee;

        Calcul calcul = new Calcul(zonesAnalysees(parkingId));
        releveRepository.occupationParReleve(parkingId, debut, fin).forEach(calcul::ajouterReleve);
        releveRepository.occupationParZone(parkingId, debut, fin).forEach(calcul::ajouterZone);
        stationnementRepository.commencesPendant(debut, fin, parkingId).forEach(calcul::ajouterStationnement);
        infractionRepository.releveesPendant(debut, fin, parkingId, StatutInfraction.ANNULEE)
                .forEach(calcul::ajouterInfraction);

        int jours = (int) ChronoUnit.DAYS.between(premierJour, dernierJour) + 1;
        return new TableauDeBordAnalytiqueDto(
                new Periode(premierJour, dernierJour, jours, debut, fin),
                parking == null ? null : new ParkingAnalyse(parking.getId(), parking.getNom()),
                calcul.indicateurs(),
                calcul.parJour(premierJour, dernierJour, fin),
                calcul.profilHoraire(),
                calcul.profilHebdomadaire(),
                calcul.parZone(),
                calcul.parMotif(),
                maintenant);
    }

    /** Les zones du périmètre (avec leur parking) et leur nombre de places en service. */
    private Map<Zone, Integer> zonesAnalysees(Long parkingId) {
        Map<Long, Integer> placesEnService = new HashMap<>();
        for (CompteurStatutPlaces compteur : placeRepository.compterParZoneEtStatut()) {
            if (compteur.getStatut() != StatutPlace.HORS_SERVICE) {
                placesEnService.merge(compteur.getZoneId(), compteur.getTotal().intValue(), Integer::sum);
            }
        }
        Map<Zone, Integer> zones = new LinkedHashMap<>();
        for (Zone zone : zoneRepository.trouverAvecParking(parkingId)) {
            zones.put(zone, placesEnService.getOrDefault(zone.getId(), 0));
        }
        return zones;
    }

    private static void verifierPeriode(LocalDate premierJour, LocalDate dernierJour, LocalDate aujourdHui) {
        if (premierJour.isAfter(dernierJour)) {
            throw periodeInvalide("La date de début (" + premierJour + ") est après la date de fin (" + dernierJour + ").");
        }
        if (premierJour.isAfter(aujourdHui)) {
            throw periodeInvalide("La période commence dans le futur : il n'y a encore aucune donnée à analyser.");
        }
        if (ChronoUnit.DAYS.between(premierJour, dernierJour) + 1 > JOURS_MAX) {
            throw periodeInvalide("La période ne peut pas dépasser " + JOURS_MAX + " jours.");
        }
    }

    private static LocalDate jour(String valeur, String nom) {
        if (valeur == null || valeur.isBlank()) return null;
        try {
            return LocalDate.parse(valeur.trim());
        } catch (DateTimeParseException e) {
            throw periodeInvalide("La date « " + valeur.trim() + " » (" + nom + ") est invalide : le format attendu est AAAA-MM-JJ.");
        }
    }

    private static StatistiquesException periodeInvalide(String message) {
        return new StatistiquesException(HttpStatus.BAD_REQUEST, "PERIODE_INVALIDE", message);
    }

    /** Pourcentage arrondi à 0,1 ; null quand le dénominateur est nul. */
    static Double pourcentage(double numerateur, double denominateur) {
        if (denominateur <= 0) return null;
        return Math.round(numerateur * 1000.0 / denominateur) / 10.0;
    }

    /**
     * Accumulateurs de la période. Occupation : places prises et places en service additionnées sur les relevés, par
     * jour, par heure de la journée, par jour de la semaine et par zone. Demande et infractions : comptées par jour,
     * par zone et par motif.
     */
    private static final class Calcul {

        private final Map<Zone, Integer> zones;
        private final Map<Long, Zone> zonesParId = new HashMap<>();
        private final int capacite;

        private final Taux total = new Taux();
        private final Map<LocalDate, Taux> occupationParJour = new HashMap<>();
        private final Taux[] occupationParHeure = nouveaux(24);
        private final Taux[] occupationParJourSemaine = nouveaux(7);
        private final Map<Long, Taux> occupationParZone = new HashMap<>();
        private OccupationReleve releveDuPic;
        private double tauxDuPic = -1;

        private final Map<Long, Long> infractionsParZone = new HashMap<>();
        private final Map<LocalDate, Long> stationnementsParJour = new HashMap<>();
        private final Map<LocalDate, Long> infractionsParJour = new HashMap<>();
        private final Map<String, Long> infractionsParMotif = new HashMap<>();
        private long stationnements;
        private long minutesDeStationnement;
        private long infractions;

        Calcul(Map<Zone, Integer> zones) {
            this.zones = zones;
            this.capacite = zones.values().stream().mapToInt(Integer::intValue).sum();
            zones.keySet().forEach(zone -> zonesParId.put(zone.getId(), zone));
        }

        /** Un passage de l'historisation : toutes les zones du périmètre à cet instant, additionnées. */
        void ajouterReleve(OccupationReleve releve) {
            long prises = releve.getOccupees() + releve.getReservees();
            long enService = releve.getPlaces() - releve.getHorsService();
            LocalDateTime date = releve.getDateReleve();
            total.ajouter(prises, enService);
            occupationParJour.computeIfAbsent(date.toLocalDate(), jour -> new Taux()).ajouter(prises, enService);
            occupationParHeure[date.getHour()].ajouter(prises, enService);
            occupationParJourSemaine[date.getDayOfWeek().getValue() - 1].ajouter(prises, enService);
            // Le pic : le relevé le plus chargé ; à égalité, le premier (comme le suivi de l'occupation, US12).
            double taux = enService == 0 ? 0 : (double) prises / enService;
            if (prises > 0 && taux > tauxDuPic) {
                tauxDuPic = taux;
                releveDuPic = releve;
            }
        }

        void ajouterZone(OccupationZone zone) {
            occupationParZone.computeIfAbsent(zone.getZoneId(), id -> new Taux())
                    .ajouter(zone.getPrises(), zone.getEnService());
        }

        /** Demande : un stationnement commencé pendant la période, et sa durée (sortie réelle, sinon fin payée). */
        void ajouterStationnement(Stationnement stationnement) {
            if (!zonesParId.containsKey(stationnement.getPlace().getZone().getId())) return;
            LocalDateTime sortie = stationnement.getFinReelle() != null
                    ? stationnement.getFinReelle() : stationnement.getFinPrevue();
            stationnements++;
            minutesDeStationnement += Math.max(0, Duration.between(stationnement.getDebut(), sortie).toMinutes());
            stationnementsParJour.merge(stationnement.getDebut().toLocalDate(), 1L, Long::sum);
        }

        void ajouterInfraction(Infraction infraction) {
            if (!zonesParId.containsKey(infraction.getZone().getId())) return;
            infractions++;
            infractionsParZone.merge(infraction.getZone().getId(), 1L, Long::sum);
            infractionsParJour.merge(infraction.getDateInfraction().toLocalDate(), 1L, Long::sum);
            infractionsParMotif.merge(infraction.getMotif().name(), 1L, Long::sum);
        }

        Indicateurs indicateurs() {
            Pic pic = null;
            if (releveDuPic != null) {
                LocalDateTime debutPic = releveDuPic.getDateReleve();
                pic = new Pic(debutPic, debutPic.plusMinutes(MINUTES_PAR_RELEVE),
                        pourcentage(releveDuPic.getOccupees() + releveDuPic.getReservees(),
                                releveDuPic.getPlaces() - releveDuPic.getHorsService()),
                        releveDuPic.getOccupees() + releveDuPic.getReservees());
            }
            Heure pointe = profilHoraire().stream()
                    .filter(heure -> heure.tauxOccupation() != null && heure.tauxOccupation() > 0)
                    .max(Comparator.comparingDouble(Heure::tauxOccupation))
                    .orElse(null);

            return new Indicateurs(
                    capacite,
                    total.pourcentage(),
                    pic,
                    pointe == null ? null : pointe.heure(),
                    pointe == null ? null : pointe.tauxOccupation(),
                    stationnements,
                    stationnements == 0 ? null : Math.round((double) minutesDeStationnement / stationnements),
                    infractions,
                    pourcentage(infractions, stationnements));
        }

        /** Une entrée par jour de la période déjà commencé (jusqu'à {@code fin}, l'heure actuelle au plus tard). */
        List<Jour> parJour(LocalDate premierJour, LocalDate dernierJour, LocalDateTime fin) {
            List<Jour> jours = new ArrayList<>();
            for (LocalDate date = premierJour; !date.isAfter(dernierJour) && date.atStartOfDay().isBefore(fin);
                 date = date.plusDays(1)) {
                Taux taux = occupationParJour.get(date);
                jours.add(new Jour(date, taux == null ? null : taux.pourcentage(),
                        stationnementsParJour.getOrDefault(date, 0L), infractionsParJour.getOrDefault(date, 0L)));
            }
            return jours;
        }

        List<Heure> profilHoraire() {
            List<Heure> profil = new ArrayList<>(24);
            for (int heure = 0; heure < 24; heure++) {
                profil.add(new Heure(heure, occupationParHeure[heure].pourcentage()));
            }
            return profil;
        }

        List<JourSemaine> profilHebdomadaire() {
            List<JourSemaine> profil = new ArrayList<>(7);
            for (DayOfWeek jour : DayOfWeek.values()) {
                profil.add(new JourSemaine(jour.getValue(), jour.getDisplayName(TextStyle.FULL, FRANCAIS),
                        occupationParJourSemaine[jour.getValue() - 1].pourcentage()));
            }
            return profil;
        }

        List<TableauDeBordAnalytiqueDto.Zone> parZone() {
            List<TableauDeBordAnalytiqueDto.Zone> resultat = new ArrayList<>();
            zones.forEach((zone, places) -> {
                Taux taux = occupationParZone.get(zone.getId());
                resultat.add(new TableauDeBordAnalytiqueDto.Zone(
                        zone.getId(), zone.getCode(), zone.getNom(), zone.getParking().getId(),
                        zone.getParking().getNom(), places, taux == null ? null : taux.pourcentage(),
                        infractionsParZone.getOrDefault(zone.getId(), 0L)));
            });
            resultat.sort(Comparator.comparing((TableauDeBordAnalytiqueDto.Zone zone) ->
                            zone.tauxOccupation() == null ? -1 : zone.tauxOccupation()).reversed()
                    .thenComparing(TableauDeBordAnalytiqueDto.Zone::parking)
                    .thenComparing(TableauDeBordAnalytiqueDto.Zone::code));
            return resultat;
        }

        List<Motif> parMotif() {
            return infractionsParMotif.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                    .map(entree -> new Motif(entree.getKey(), entree.getValue()))
                    .toList();
        }

        private static Taux[] nouveaux(int nombre) {
            Taux[] taux = new Taux[nombre];
            for (int i = 0; i < nombre; i++) taux[i] = new Taux();
            return taux;
        }
    }

    /** Places prises et places en service additionnées sur des relevés ; taux null sans relevé ni place en service. */
    private static final class Taux {
        private long prises;
        private long enService;

        void ajouter(long prisesDuReleve, long enServiceDuReleve) {
            prises += prisesDuReleve;
            enService += enServiceDuReleve;
        }

        Double pourcentage() {
            return StatistiquesService.pourcentage(prises, enService);
        }
    }
}
