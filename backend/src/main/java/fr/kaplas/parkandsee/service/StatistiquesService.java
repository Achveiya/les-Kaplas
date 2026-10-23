package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.CompteurStatutPlaces;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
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
 * <p>Indicateurs agrégés : taux d'occupation moyen, pics d'affluence (l'heure la plus chargée de la période, l'heure de
 * pointe de la journée, le profil par heure et par jour de la semaine) et taux d'infractions (infractions pour
 * 100 stationnements). Tout est calculé à la lecture, à partir des stationnements et des infractions enregistrés :
 * il n'y a pas de table de statistiques à tenir à jour.</p>
 *
 * <p>Méthode : la période est découpée en heures. Chaque stationnement ajoute à chaque heure le temps pendant lequel
 * il a occupé sa place ; le taux d'une heure est ce temps divisé par (places en service x durée de l'heure). Le temps
 * analysé s'arrête à l'heure actuelle : une période qui finit aujourd'hui n'est pas diluée par les heures à venir.</p>
 *
 * <p>L'application ne note pas encore l'heure de sortie réelle (pas de capteur) : quand elle est inconnue, la fin
 * prévue payée sert de fin d'occupation. Les places hors service sont exclues de la capacité, et leurs stationnements
 * du calcul d'occupation.</p>
 */
@Service
@Transactional(readOnly = true)
public class StatistiquesService {

    /** Période analysée sans dates : les 7 derniers jours, aujourd'hui compris. */
    static final int JOURS_PAR_DEFAUT = 7;
    /** Période la plus longue acceptée (une année bissextile). */
    static final int JOURS_MAX = 366;

    private static final long SECONDES_PAR_HEURE = 3600;
    private static final Locale FRANCAIS = Locale.FRENCH;

    private final StationnementRepository stationnementRepository;
    private final InfractionRepository infractionRepository;
    private final PlaceRepository placeRepository;
    private final ZoneRepository zoneRepository;
    private final ParkingRepository parkingRepository;

    public StatistiquesService(StationnementRepository stationnementRepository,
                               InfractionRepository infractionRepository, PlaceRepository placeRepository,
                               ZoneRepository zoneRepository, ParkingRepository parkingRepository) {
        this.stationnementRepository = stationnementRepository;
        this.infractionRepository = infractionRepository;
        this.placeRepository = placeRepository;
        this.zoneRepository = zoneRepository;
        this.parkingRepository = parkingRepository;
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

        Calcul calcul = new Calcul(debut, fin, zonesAnalysees(parkingId));
        stationnementRepository.occupantLaPeriode(debut, fin, parkingId).forEach(calcul::ajouterStationnement);
        infractionRepository.releveesPendant(debut, fin, parkingId, StatutInfraction.ANNULEE)
                .forEach(calcul::ajouterInfraction);

        int jours = (int) ChronoUnit.DAYS.between(premierJour, dernierJour) + 1;
        return new TableauDeBordAnalytiqueDto(
                new Periode(premierJour, dernierJour, jours, debut, fin),
                parking == null ? null : new ParkingAnalyse(parking.getId(), parking.getNom()),
                calcul.indicateurs(),
                calcul.parJour(premierJour, dernierJour),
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
     * Accumulateurs de la période : temps occupé par heure et par zone, stationnements et infractions par jour, par
     * zone et par motif. Les heures sont repérées par leur rang depuis le début de la période.
     */
    private static final class Calcul {

        private final LocalDateTime debut;
        private final LocalDateTime fin;
        private final long secondesAnalysees;
        private final int capacite;
        private final Map<Zone, Integer> zones;
        private final Map<Long, Zone> zonesParId = new HashMap<>();
        /** Secondes x places occupées, par heure de la période. */
        private final long[] occupationParHeure;
        private final Map<Long, Long> occupationParZone = new HashMap<>();
        private final Map<Long, Long> infractionsParZone = new HashMap<>();
        private final Map<LocalDate, Long> stationnementsParJour = new HashMap<>();
        private final Map<LocalDate, Long> infractionsParJour = new HashMap<>();
        private final Map<String, Long> infractionsParMotif = new HashMap<>();
        private long stationnements;
        private long minutesDeStationnement;
        private long infractions;

        Calcul(LocalDateTime debut, LocalDateTime fin, Map<Zone, Integer> zones) {
            this.debut = debut;
            this.fin = fin;
            this.zones = zones;
            this.secondesAnalysees = Math.max(0, Duration.between(debut, fin).getSeconds());
            this.capacite = zones.values().stream().mapToInt(Integer::intValue).sum();
            this.occupationParHeure = new long[(int) ((secondesAnalysees + SECONDES_PAR_HEURE - 1) / SECONDES_PAR_HEURE)];
            zones.keySet().forEach(zone -> zonesParId.put(zone.getId(), zone));
        }

        void ajouterStationnement(Stationnement stationnement) {
            Zone zone = zonesParId.get(stationnement.getPlace().getZone().getId());
            if (zone == null) return;
            LocalDateTime sortie = stationnement.getFinReelle() != null
                    ? stationnement.getFinReelle() : stationnement.getFinPrevue();

            // Demande : stationnements commencés pendant la période, et leur durée.
            if (!stationnement.getDebut().isBefore(debut) && stationnement.getDebut().isBefore(fin)) {
                stationnements++;
                minutesDeStationnement += Math.max(0, Duration.between(stationnement.getDebut(), sortie).toMinutes());
                stationnementsParJour.merge(stationnement.getDebut().toLocalDate(), 1L, Long::sum);
            }

            // Occupation : seulement les places en service, et la partie du stationnement comprise dans la période.
            if (stationnement.getPlace().getStatut() == StatutPlace.HORS_SERVICE) return;
            long depart = Math.max(0, Duration.between(debut, stationnement.getDebut()).getSeconds());
            long arrivee = Math.min(secondesAnalysees, Duration.between(debut, sortie).getSeconds());
            if (arrivee <= depart) return;
            occupationParZone.merge(zone.getId(), arrivee - depart, Long::sum);
            for (long heure = depart / SECONDES_PAR_HEURE; heure * SECONDES_PAR_HEURE < arrivee; heure++) {
                long debutHeure = heure * SECONDES_PAR_HEURE;
                long recouvrement = Math.min(arrivee, debutHeure + SECONDES_PAR_HEURE) - Math.max(depart, debutHeure);
                occupationParHeure[(int) heure] += recouvrement;
            }
        }

        void ajouterInfraction(Infraction infraction) {
            if (!zonesParId.containsKey(infraction.getZone().getId())) return;
            infractions++;
            infractionsParZone.merge(infraction.getZone().getId(), 1L, Long::sum);
            infractionsParJour.merge(infraction.getDateInfraction().toLocalDate(), 1L, Long::sum);
            infractionsParMotif.merge(infraction.getMotif().name(), 1L, Long::sum);
        }

        Indicateurs indicateurs() {
            long occupationTotale = 0;
            for (long occupation : occupationParHeure) occupationTotale += occupation;

            Pic pic = null;
            int rangPic = -1;
            double tauxPic = 0;
            for (int rang = 0; rang < occupationParHeure.length; rang++) {
                double taux = taux(occupationParHeure[rang], dureeHeure(rang));
                if (occupationParHeure[rang] > 0 && taux > tauxPic) {
                    tauxPic = taux;
                    rangPic = rang;
                }
            }
            if (rangPic >= 0) {
                long duree = dureeHeure(rangPic);
                LocalDateTime debutPic = debut.plusHours(rangPic);
                pic = new Pic(debutPic, debutPic.plusSeconds(duree), pourcentage(occupationParHeure[rangPic], (double) capacite * duree),
                        Math.round(occupationParHeure[rangPic] * 10.0 / duree) / 10.0);
            }

            Heure pointe = profilHoraire().stream()
                    .filter(heure -> heure.tauxOccupation() != null && heure.tauxOccupation() > 0)
                    .max(Comparator.comparingDouble(Heure::tauxOccupation))
                    .orElse(null);

            return new Indicateurs(
                    capacite,
                    pourcentage(occupationTotale, (double) capacite * secondesAnalysees),
                    pic,
                    pointe == null ? null : pointe.heure(),
                    pointe == null ? null : pointe.tauxOccupation(),
                    stationnements,
                    stationnements == 0 ? null : Math.round((double) minutesDeStationnement / stationnements),
                    infractions,
                    pourcentage(infractions, stationnements));
        }

        List<Jour> parJour(LocalDate premierJour, LocalDate dernierJour) {
            List<Jour> jours = new ArrayList<>();
            for (LocalDate date = premierJour; !date.isAfter(dernierJour) && date.atStartOfDay().isBefore(fin);
                 date = date.plusDays(1)) {
                int premiereHeure = (int) ChronoUnit.HOURS.between(debut, date.atStartOfDay());
                int derniereHeure = Math.min(premiereHeure + 24, occupationParHeure.length);
                jours.add(new Jour(date, tauxDesHeures(premiereHeure, derniereHeure, rang -> true),
                        stationnementsParJour.getOrDefault(date, 0L), infractionsParJour.getOrDefault(date, 0L)));
            }
            return jours;
        }

        List<Heure> profilHoraire() {
            List<Heure> profil = new ArrayList<>(24);
            for (int heure = 0; heure < 24; heure++) {
                int heureDuJour = heure;
                profil.add(new Heure(heure, tauxDesHeures(0, occupationParHeure.length,
                        rang -> debut.plusHours(rang).getHour() == heureDuJour)));
            }
            return profil;
        }

        List<JourSemaine> profilHebdomadaire() {
            List<JourSemaine> profil = new ArrayList<>(7);
            for (DayOfWeek jour : DayOfWeek.values()) {
                profil.add(new JourSemaine(jour.getValue(), jour.getDisplayName(TextStyle.FULL, FRANCAIS),
                        tauxDesHeures(0, occupationParHeure.length,
                                rang -> debut.plusHours(rang).getDayOfWeek() == jour)));
            }
            return profil;
        }

        List<TableauDeBordAnalytiqueDto.Zone> parZone() {
            List<TableauDeBordAnalytiqueDto.Zone> resultat = new ArrayList<>();
            zones.forEach((zone, places) -> resultat.add(new TableauDeBordAnalytiqueDto.Zone(
                    zone.getId(), zone.getCode(), zone.getNom(), zone.getParking().getId(), zone.getParking().getNom(),
                    places,
                    pourcentage(occupationParZone.getOrDefault(zone.getId(), 0L), (double) places * secondesAnalysees),
                    infractionsParZone.getOrDefault(zone.getId(), 0L))));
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

        /** Taux d'occupation des heures [de, a[ de la période retenues par le filtre ; null sans temps ou sans place. */
        private Double tauxDesHeures(int de, int a, java.util.function.IntPredicate retenue) {
            long occupation = 0;
            long duree = 0;
            for (int rang = Math.max(0, de); rang < a; rang++) {
                if (!retenue.test(rang)) continue;
                occupation += occupationParHeure[rang];
                duree += dureeHeure(rang);
            }
            return pourcentage(occupation, (double) capacite * duree);
        }

        private double taux(long occupation, long duree) {
            return capacite == 0 || duree == 0 ? 0 : (double) occupation / ((double) capacite * duree);
        }

        /** Durée analysée de l'heure de rang donné : 3600 s, sauf la dernière quand la période s'arrête maintenant. */
        private long dureeHeure(int rang) {
            return Math.min(SECONDES_PAR_HEURE, secondesAnalysees - rang * SECONDES_PAR_HEURE);
        }
    }
}
