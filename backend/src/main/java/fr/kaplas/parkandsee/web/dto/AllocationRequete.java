package fr.kaplas.parkandsee.web.dto;

/**
 * Corps de POST /api/allocations : la place, l'employé et la période d'allocation.
 *
 * @param debut début de la période, au format AAAA-MM-JJTHH:MM (heure locale), ex. "2026-10-20T08:00"
 * @param fin   fin de la période, même format ; après le début et dans le futur
 */
public record AllocationRequete(Long placeId, Long employeId, String debut, String fin) {
}
