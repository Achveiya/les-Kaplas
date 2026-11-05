package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.StatutAllocation;

import java.time.LocalDateTime;

/**
 * SCRUM-26 - Une allocation de place telle qu'elle est renvoyée au gestionnaire.
 *
 * {@code statut} : A_VENIR, EN_COURS, TERMINEE ou REVOQUEE, calculé à la demande à partir des dates.
 * {@code revoqueeLe} : null tant que l'allocation n'a pas été révoquée.
 * {@code notifieeLe} : quand l'employé a été prévenu ; null si la notification n'a pas pu être envoyée.
 */
public record AllocationDto(
        Long id,
        StatutAllocation statut,
        LocalDateTime debut,
        LocalDateTime fin,
        LocalDateTime creeLe,
        LocalDateTime revoqueeLe,
        LocalDateTime notifieeLe,
        Long placeId,
        String place,
        String zone,
        Integer niveau,
        Long parkingId,
        String parking,
        Long employeId,
        String employe,
        String employeEmail,
        String attribuePar) {
}
