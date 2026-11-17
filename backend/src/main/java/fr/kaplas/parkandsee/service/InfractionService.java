package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.CompteurInfractions;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.web.dto.InfractionDto;
import fr.kaplas.parkandsee.web.dto.InfractionsZoneDto;
import fr.kaplas.parkandsee.web.dto.PageInfractionsDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * US14 - Historique des infractions (verbalisations) consulté par un agent : liste filtrable par zone, parking,
 * motif, période et plaque, et regroupement par zone. Lecture seule : la création d'une infraction relève de la
 * verbalisation (US13).
 */
@Service
@Transactional(readOnly = true)
public class InfractionService {

    public static final int TAILLE_PAR_DEFAUT = 20;
    public static final int TAILLE_MAX = 100;

    /** Bornes utilisées quand la période n'est pas précisée : tout l'historique. */
    private static final LocalDateTime DEBUT_HISTORIQUE = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final LocalDateTime FIN_HISTORIQUE = LocalDateTime.of(9999, 12, 31, 0, 0);

    private static final Sort PLUS_RECENTES_D_ABORD =
            Sort.by(Sort.Order.desc("dateInfraction"), Sort.Order.desc("id"));

    private final InfractionRepository infractionRepository;
    private final ZoneRepository zoneRepository;
    private final ParkingRepository parkingRepository;

    public InfractionService(InfractionRepository infractionRepository, ZoneRepository zoneRepository,
                             ParkingRepository parkingRepository) {
        this.infractionRepository = infractionRepository;
        this.zoneRepository = zoneRepository;
        this.parkingRepository = parkingRepository;
    }

    /**
     * Les infractions, de la plus récente à la plus ancienne. Chaque filtre est facultatif ; {@code du} et {@code au}
     * sont des jours (AAAA-MM-JJ), inclus tous les deux.
     */
    public PageInfractionsDto historique(Long zoneId, Long parkingId, String motif, String du, String au,
                                         String plaque, Integer page, Integer taille) {
        int numeroPage = page == null ? 0 : page;
        int taillePage = taille == null ? TAILLE_PAR_DEFAUT : taille;
        if (numeroPage < 0 || taillePage < 1 || taillePage > TAILLE_MAX) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "PAGINATION_INVALIDE",
                    "La page commence à 0 et contient de 1 à " + TAILLE_MAX + " infractions.");
        }
        verifierZoneEtParking(zoneId, parkingId);
        LocalDateTime debut = debutDuJour(du);
        LocalDateTime fin = finDuJour(au);
        verifierPeriode(debut, fin);
        MotifInfraction motifFiltre = motif(motif);
        String immatriculation = plaque == null || plaque.isBlank() ? null : ControleService.normaliser(plaque);

        Specification<Infraction> filtre = (racine, requete, cb) -> cb.conjunction();
        if (zoneId != null) {
            filtre = filtre.and((racine, requete, cb) -> cb.equal(racine.get("zone").get("id"), zoneId));
        }
        if (parkingId != null) {
            filtre = filtre.and((racine, requete, cb) -> cb.equal(racine.get("zone").get("parking").get("id"), parkingId));
        }
        if (motifFiltre != null) {
            filtre = filtre.and((racine, requete, cb) -> cb.equal(racine.get("motif"), motifFiltre));
        }
        if (debut != null) {
            filtre = filtre.and((racine, requete, cb) ->
                    cb.greaterThanOrEqualTo(racine.<LocalDateTime>get("dateInfraction"), debut));
        }
        if (fin != null) {
            filtre = filtre.and((racine, requete, cb) -> cb.lessThan(racine.<LocalDateTime>get("dateInfraction"), fin));
        }
        if (immatriculation != null) {
            filtre = filtre.and((racine, requete, cb) -> cb.equal(racine.get("immatriculation"), immatriculation));
        }

        Page<Infraction> resultat = infractionRepository.findAll(filtre,
                PageRequest.of(numeroPage, taillePage, PLUS_RECENTES_D_ABORD));
        return new PageInfractionsDto(resultat.getContent().stream().map(InfractionService::versDto).toList(),
                numeroPage, taillePage, resultat.getTotalElements(), resultat.getTotalPages());
    }

    /**
     * Le nombre d'infractions de chaque zone (toutes les zones, ou celles d'un parking) sur la période, détaillé
     * par motif. Les zones sans infraction sont incluses avec un total de 0. Ordre : parking, niveau, code de zone.
     */
    public List<InfractionsZoneDto> parZone(Long parkingId, String du, String au) {
        verifierZoneEtParking(null, parkingId);
        LocalDateTime debut = debutDuJour(du);
        LocalDateTime fin = finDuJour(au);
        verifierPeriode(debut, fin);

        Map<Long, List<CompteurInfractions>> compteurs = new HashMap<>();
        for (CompteurInfractions compteur : infractionRepository.compterParZoneEtMotif(
                debut == null ? DEBUT_HISTORIQUE : debut, fin == null ? FIN_HISTORIQUE : fin)) {
            compteurs.computeIfAbsent(compteur.getZoneId(), cle -> new ArrayList<>()).add(compteur);
        }

        List<InfractionsZoneDto> zones = new ArrayList<>();
        for (Zone zone : zoneRepository.trouverAvecParking(parkingId)) {
            Map<MotifInfraction, Long> parMotif = new EnumMap<>(MotifInfraction.class);
            long total = 0;
            LocalDateTime derniere = null;
            for (CompteurInfractions compteur : compteurs.getOrDefault(zone.getId(), List.of())) {
                parMotif.put(compteur.getMotif(), compteur.getTotal());
                total += compteur.getTotal();
                if (derniere == null || compteur.getDerniere().isAfter(derniere)) derniere = compteur.getDerniere();
            }
            zones.add(new InfractionsZoneDto(zone.getId(), zone.getCode(), zone.getNom(), zone.getNiveau(),
                    zone.getParking().getId(), zone.getParking().getNom(), total, parMotif,
                    derniere == null ? null : derniere.truncatedTo(ChronoUnit.SECONDS)));
        }
        return zones;
    }

    private void verifierZoneEtParking(Long zoneId, Long parkingId) {
        if (zoneId != null && !zoneRepository.existsById(zoneId)) {
            throw new ControleException(HttpStatus.NOT_FOUND, "ZONE_INCONNUE", "Zone introuvable : " + zoneId + ".");
        }
        if (parkingId != null && !parkingRepository.existsById(parkingId)) {
            throw new ControleException(HttpStatus.NOT_FOUND, "PARKING_INCONNU", "Parking introuvable : " + parkingId + ".");
        }
    }

    private static void verifierPeriode(LocalDateTime debut, LocalDateTime fin) {
        if (debut != null && fin != null && !debut.isBefore(fin)) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "PERIODE_INVALIDE",
                    "La date de début doit précéder la date de fin.");
        }
    }

    /** "2026-10-01" -> 2026-10-01T00:00 ; null si le jour n'est pas précisé. */
    private static LocalDateTime debutDuJour(String jour) {
        LocalDate date = jour(jour);
        return date == null ? null : date.atStartOfDay();
    }

    /** "2026-10-12" -> 2026-10-13T00:00 (exclu) : le dernier jour est inclus en entier. */
    private static LocalDateTime finDuJour(String jour) {
        LocalDate date = jour(jour);
        return date == null ? null : date.plusDays(1).atStartOfDay();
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

    /** Le motif saisi (minuscules acceptées) ; null s'il est vide ; 400 MOTIF_INVALIDE s'il est inconnu. */
    static MotifInfraction motif(String motif) {
        if (motif == null || motif.isBlank()) return null;
        try {
            return MotifInfraction.valueOf(motif.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "MOTIF_INVALIDE",
                    "Motif inconnu. Valeurs possibles : " + Arrays.stream(MotifInfraction.values())
                            .map(Enum::name).collect(Collectors.joining(", ")) + ".");
        }
    }

    /** Aussi utilisé par la verbalisation (US13) pour renvoyer l'infraction créée. */
    static InfractionDto versDto(Infraction infraction) {
        Zone zone = infraction.getZone();
        return new InfractionDto(infraction.getId(), infraction.getImmatriculation(),
                infraction.getVehicule() == null ? null : infraction.getVehicule().getType(),
                infraction.getMotif(), infraction.getStatut(),
                infraction.getDateInfraction().truncatedTo(ChronoUnit.SECONDS), infraction.getMontant(),
                zone.getParking().getId(), zone.getParking().getNom(),
                zone.getId(), zone.getCode(), zone.getNom(), zone.getNiveau(),
                infraction.getPlace() == null ? null : infraction.getPlace().getNumero(),
                nomCourt(infraction.getAgent()), infraction.getCommentaire(),
                infraction.getStatutTransmission(), infraction.getReferenceExterne(),
                infraction.getMessageTransmission(), infraction.getTentativesTransmission(), infraction.isAvecPhoto(),
                infraction.getPayeLe());
    }

    /** "Sami D." : l'historique n'affiche pas le nom complet ni l'e-mail de l'agent. */
    private static String nomCourt(Utilisateur utilisateur) {
        String nom = utilisateur.getNom();
        return nom == null || nom.isBlank() ? utilisateur.getPrenom() : utilisateur.getPrenom() + " " + nom.charAt(0) + ".";
    }
}
