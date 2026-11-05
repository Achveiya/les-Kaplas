package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.ChangementStatutPlace;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.ReleveOccupation;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ChangementStatutPlaceRepository;
import fr.kaplas.parkandsee.repository.CompteurStatutPlaces;
import fr.kaplas.parkandsee.repository.OccupationReleve;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReleveOccupationRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.web.dto.HistoriqueOccupationDto;
import fr.kaplas.parkandsee.web.dto.HistoriqueOccupationDto.Pic;
import fr.kaplas.parkandsee.web.dto.HistoriqueOccupationDto.Point;
import fr.kaplas.parkandsee.web.dto.HistoriquePlaceDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * US12 - Suivi de l'occupation des places dans le temps, pour le gestionnaire : l'historisation (un relevé par zone
 * à intervalle régulier, voir {@link HistorisationOccupation}) et la consultation de l'évolution d'un parking sur une
 * période. Aussi l'historique de chaque place, enregistré à chaque changement de statut (voir
 * {@link #changerStatut}).
 */
@Service
@Transactional(readOnly = true)
public class OccupationService {

    /** Période affichée quand elle n'est pas précisée : les 7 derniers jours, aujourd'hui compris. */
    static final int JOURS_PAR_DEFAUT = 7;
    /** Période la plus longue consultable d'un coup. */
    static final int JOURS_MAX = 366;
    /** Période la plus longue pour l'historique d'une place (une ligne par jour à l'écran). */
    static final int JOURS_MAX_PLACE = 31;
    /** Nombre de points au-delà duquel les relevés sont regroupés par intervalles plus longs. */
    static final int POINTS_MAX = 200;
    /** Intervalles de regroupement possibles, du plus fin au plus large, en minutes. */
    static final int[] PAS_MINUTES = {15, 30, 60, 120, 180, 360, 720, 1440};

    private final ReleveOccupationRepository releveRepository;
    private final PlaceRepository placeRepository;
    private final ZoneRepository zoneRepository;
    private final ParkingRepository parkingRepository;
    private final ChangementStatutPlaceRepository changementRepository;

    public OccupationService(ReleveOccupationRepository releveRepository, PlaceRepository placeRepository,
                             ZoneRepository zoneRepository, ParkingRepository parkingRepository,
                             ChangementStatutPlaceRepository changementRepository) {
        this.releveRepository = releveRepository;
        this.placeRepository = placeRepository;
        this.zoneRepository = zoneRepository;
        this.parkingRepository = parkingRepository;
        this.changementRepository = changementRepository;
    }

    /**
     * Change le statut d'une place et l'inscrit dans son historique. Sans effet si la place a déjà ce statut.
     * Tout changement de {@code place.statut} passe par ici, sinon l'historique de la place serait faux.
     */
    @Transactional
    public void changerStatut(Place place, StatutPlace statut, LocalDateTime date) {
        if (place.getStatut() == statut) return;
        place.setStatut(statut);
        changementRepository.save(new ChangementStatutPlace(place, date.truncatedTo(ChronoUnit.SECONDS), statut));
    }

    /**
     * Relève l'occupation de chaque zone à {@code maintenant} (à la minute). Sans effet si un relevé existe déjà pour
     * cette minute : relancé, le traitement ne crée pas de doublon.
     *
     * @return le nombre de zones relevées
     */
    @Transactional
    public int historiser(LocalDateTime maintenant) {
        LocalDateTime instant = maintenant.truncatedTo(ChronoUnit.MINUTES);
        if (releveRepository.existsByDateReleve(instant)) return 0;

        Map<Long, Map<StatutPlace, Long>> parZone = new HashMap<>();
        for (CompteurStatutPlaces compteur : placeRepository.compterParZoneEtStatut()) {
            parZone.computeIfAbsent(compteur.getZoneId(), cle -> new EnumMap<>(StatutPlace.class))
                    .put(compteur.getStatut(), compteur.getTotal());
        }
        List<ReleveOccupation> releves = new ArrayList<>();
        for (Zone zone : zoneRepository.findAll()) {
            Map<StatutPlace, Long> statuts = parZone.getOrDefault(zone.getId(), Map.of());
            releves.add(new ReleveOccupation(zone, instant,
                    statuts.getOrDefault(StatutPlace.LIBRE, 0L).intValue(),
                    statuts.getOrDefault(StatutPlace.OCCUPEE, 0L).intValue(),
                    statuts.getOrDefault(StatutPlace.RESERVEE, 0L).intValue(),
                    statuts.getOrDefault(StatutPlace.HORS_SERVICE, 0L).intValue()));
        }
        releveRepository.saveAll(releves);
        return releves.size();
    }

    /**
     * L'évolution de l'occupation d'un parking (tous les parkings si {@code parkingId} est null) entre les jours
     * {@code du} et {@code au} (AAAA-MM-JJ, inclus). Sans période : les 7 derniers jours ; avec une seule borne, la
     * période fait 7 jours à partir d'elle (ou jusqu'à elle).
     */
    public HistoriqueOccupationDto historique(Long parkingId, String du, String au) {
        Parking parking = null;
        if (parkingId != null) {
            parking = parkingRepository.findById(parkingId).orElseThrow(() -> new ControleException(
                    HttpStatus.NOT_FOUND, "PARKING_INCONNU", "Parking introuvable : " + parkingId + "."));
        }
        Jours jours = jours(du, au, JOURS_MAX);
        LocalDate premierJour = jours.premier();
        LocalDate dernierJour = jours.dernier();

        LocalDateTime debut = premierJour.atStartOfDay();
        LocalDateTime fin = dernierJour.plusDays(1).atStartOfDay();
        int pas = pas(Duration.between(debut, fin));
        List<OccupationReleve> releves = releveRepository.occupationParReleve(parkingId, debut, fin);

        // Les relevés sont rangés dans leur intervalle, compté à partir de minuit le premier jour.
        Map<LocalDateTime, Intervalle> intervalles = new LinkedHashMap<>();
        long occupeesTotal = 0;
        long enServiceTotal = 0;
        OccupationReleve pic = null;
        for (OccupationReleve releve : releves) {
            long rang = Duration.between(debut, releve.getDateReleve()).toMinutes() / pas;
            intervalles.computeIfAbsent(debut.plusMinutes(rang * pas), cle -> new Intervalle()).ajouter(releve);
            occupeesTotal += occupees(releve);
            enServiceTotal += enService(releve);
            if (pic == null || taux(releve) > taux(pic)) pic = releve;
        }

        List<Point> points = new ArrayList<>();
        intervalles.forEach((date, intervalle) -> points.add(intervalle.point(date)));
        return new HistoriqueOccupationDto(parkingId, parking == null ? null : parking.getNom(), premierJour,
                dernierJour, pas, releves.size(),
                releves.isEmpty() ? null : arrondi(pourcentage(occupeesTotal, enServiceTotal)),
                pic == null ? null : new Pic(pic.getDateReleve(), arrondi(taux(pic))),
                points);
    }

    /**
     * L'historique d'une place entre les jours {@code du} et {@code au} (AAAA-MM-JJ, inclus ; mêmes règles que
     * {@link #historique}, 31 jours au plus), arrêté à {@code maintenant} : les périodes de statut successives.
     */
    public HistoriquePlaceDto historiquePlace(Long placeId, String du, String au, LocalDateTime maintenant) {
        Place place = placeRepository.findById(placeId).orElseThrow(() -> new ControleException(
                HttpStatus.NOT_FOUND, "PLACE_INCONNUE", "Place introuvable : " + placeId + "."));
        Jours jours = jours(du, au, JOURS_MAX_PLACE);
        LocalDateTime debut = jours.premier().atStartOfDay();
        LocalDateTime fin = jours.dernier().plusDays(1).atStartOfDay();
        if (fin.isAfter(maintenant)) fin = maintenant.truncatedTo(ChronoUnit.SECONDS);

        List<HistoriquePlaceDto.Periode> periodes = new ArrayList<>();
        if (debut.isBefore(fin)) {
            // Le statut au début de la période est celui du dernier changement d'avant : inconnu s'il n'y en a pas.
            StatutPlace statut = changementRepository
                    .findFirstByPlaceIdAndDateChangementLessThanEqualOrderByDateChangementDescIdDesc(placeId, debut)
                    .map(ChangementStatutPlace::getStatut).orElse(null);
            LocalDateTime depuis = debut;
            for (ChangementStatutPlace changement : changementRepository
                    .findByPlaceIdAndDateChangementGreaterThanAndDateChangementLessThanOrderByDateChangementAscIdAsc(
                            placeId, debut, fin)) {
                if (changement.getStatut() == statut) continue;
                periodes.add(periode(depuis, changement.getDateChangement(), statut));
                depuis = changement.getDateChangement();
                statut = changement.getStatut();
            }
            periodes.add(periode(depuis, fin, statut));
        }

        long minutesEnService = 0;
        long minutesPrises = 0;
        long minutesOccupees = 0;
        int occupations = 0;
        for (HistoriquePlaceDto.Periode periode : periodes) {
            if (periode.statut() == null || periode.statut() == StatutPlace.HORS_SERVICE) continue;
            minutesEnService += periode.minutes();
            if (periode.statut() != StatutPlace.LIBRE) minutesPrises += periode.minutes();
            if (periode.statut() == StatutPlace.OCCUPEE) {
                minutesOccupees += periode.minutes();
                occupations++;
            }
        }
        Zone zone = place.getZone();
        return new HistoriquePlaceDto(place.getId(), place.getNumero(), place.getType(), zone.getCode(),
                zone.getNiveau(), zone.getParking().getId(), zone.getParking().getNom(), place.getStatut(),
                jours.premier(), jours.dernier(),
                minutesEnService == 0 ? null : arrondi(pourcentage(minutesPrises, minutesEnService)),
                occupations, occupations == 0 ? null : Math.round((double) minutesOccupees / occupations), periodes);
    }

    private static HistoriquePlaceDto.Periode periode(LocalDateTime debut, LocalDateTime fin, StatutPlace statut) {
        return new HistoriquePlaceDto.Periode(debut, fin, statut, Duration.between(debut, fin).toMinutes());
    }

    /** Le plus petit intervalle qui donne au plus {@link #POINTS_MAX} points sur la période. */
    static int pas(Duration periode) {
        for (int pas : PAS_MINUTES) {
            if (periode.toMinutes() / pas <= POINTS_MAX) return pas;
        }
        return PAS_MINUTES[PAS_MINUTES.length - 1];
    }

    /** Places prises : occupées ou réservées. */
    private static long occupees(OccupationReleve releve) {
        return releve.getOccupees() + releve.getReservees();
    }

    private static long enService(OccupationReleve releve) {
        return releve.getPlaces() - releve.getHorsService();
    }

    private static double taux(OccupationReleve releve) {
        return pourcentage(occupees(releve), enService(releve));
    }

    private static double pourcentage(long partie, long total) {
        return total == 0 ? 0 : partie * 100.0 / total;
    }

    private static double arrondi(double valeur) {
        return Math.round(valeur * 10) / 10.0;
    }

    /** Premier et dernier jour d'une période, inclus. */
    private record Jours(LocalDate premier, LocalDate dernier) {
    }

    /**
     * La période demandée : sans borne, les 7 derniers jours ; avec une seule borne, 7 jours à partir d'elle (ou
     * jusqu'à elle). 400 si une date est invalide, si la période est inversée ou plus longue que {@code joursMax}.
     */
    private static Jours jours(String du, String au, int joursMax) {
        LocalDate premierJour = jour(du);
        LocalDate dernierJour = jour(au);
        if (premierJour == null && dernierJour == null) dernierJour = LocalDate.now();
        if (premierJour == null) premierJour = dernierJour.minusDays(JOURS_PAR_DEFAUT - 1);
        if (dernierJour == null) dernierJour = premierJour.plusDays(JOURS_PAR_DEFAUT - 1);
        if (dernierJour.isBefore(premierJour)) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "PERIODE_INVALIDE",
                    "La date de début doit précéder la date de fin.");
        }
        if (ChronoUnit.DAYS.between(premierJour, dernierJour) + 1 > joursMax) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "PERIODE_TROP_LONGUE",
                    "La période ne peut pas dépasser " + joursMax + " jours.");
        }
        return new Jours(premierJour, dernierJour);
    }

    private static LocalDate jour(String jour) {
        if (jour == null || jour.isBlank()) return null;
        try {
            return LocalDate.parse(jour.trim());
        } catch (DateTimeParseException e) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "DATE_INVALIDE",
                    "La date « " + jour.trim() + " » est invalide : le format attendu est AAAA-MM-JJ.");
        }
    }

    /** Les relevés d'un intervalle, additionnés pour en calculer la moyenne. */
    private static final class Intervalle {
        private int nombre;
        private long places;
        private long libres;
        private long occupees;
        private long reservees;
        private long horsService;
        private double tauxMax;

        void ajouter(OccupationReleve releve) {
            nombre++;
            places += releve.getPlaces();
            libres += releve.getLibres();
            occupees += releve.getOccupees();
            reservees += releve.getReservees();
            horsService += releve.getHorsService();
            tauxMax = Math.max(tauxMax, taux(releve));
        }

        Point point(LocalDateTime debut) {
            return new Point(debut, arrondi(pourcentage(occupees + reservees, places - horsService)), arrondi(tauxMax),
                    moyenne(places), moyenne(libres), moyenne(occupees), moyenne(reservees), moyenne(horsService));
        }

        private double moyenne(long somme) {
            return arrondi((double) somme / nombre);
        }
    }
}
