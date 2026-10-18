package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.StatutTransmission;
import fr.kaplas.parkandsee.domain.TypeVehicule;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Tableau de bord de l'agent (US11 et résumé des US13 / US14) : sa journée, les véhicules à contrôler et l'occupation
 * des parkings, à l'instant {@code genereLe}.
 */
public record TableauDeBordAgentDto(
        LocalDateTime genereLe,
        Journee journee,
        long totalAControler,
        List<VehiculeAControler> aControler,
        List<OccupationParking> occupation) {

    /** Nombre maximal de véhicules à contrôler renvoyés (les plus anciens dépassements d'abord). */
    public static final int A_CONTROLER_MAX = 20;

    /**
     * La journée de l'agent connecté, depuis minuit : infractions qu'il a relevées et leur montant (hors annulées),
     * infractions de toute l'équipe, et ses infractions dont l'envoi au service distant est à reprendre (en attente,
     * en échec ou refusé, quelle que soit leur date).
     */
    public record Journee(
            long infractionsRelevees,
            BigDecimal montantTotal,
            long infractionsEquipe,
            long aReprendre,
            List<InfractionAReprendre> infractionsAReprendre) {
    }

    public record InfractionAReprendre(
            Long id,
            String immatriculation,
            MotifInfraction motif,
            StatutTransmission statutTransmission,
            LocalDateTime dateInfraction) {
    }

    /** Un véhicule dont le stationnement a expiré et qui n'a pas encore été verbalisé pour ce dépassement. */
    public record VehiculeAControler(
            Long stationnementId,
            String immatriculation,
            TypeVehicule typeVehicule,
            Long parkingId,
            String parking,
            Long zoneId,
            String zone,
            Integer niveau,
            String place,
            LocalDateTime finPrevue,
            long minutesDepassement) {
    }

    /** Occupation d'un parking, en places, avec le détail par zone. */
    public record OccupationParking(
            Long parkingId,
            String parking,
            long places,
            long libres,
            long occupees,
            long reservees,
            long horsService,
            long aControler,
            List<OccupationZone> zones) {
    }

    public record OccupationZone(
            Long zoneId,
            String zone,
            String zoneNom,
            Integer niveau,
            long places,
            long libres,
            long occupees,
            long reservees,
            long horsService,
            long aControler) {
    }
}
