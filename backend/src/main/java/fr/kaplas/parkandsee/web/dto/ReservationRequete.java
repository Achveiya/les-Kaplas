package fr.kaplas.parkandsee.web.dto;

/**
 * Corps de POST /api/reservations : la place à réserver et le créneau demandé.
 *
 * @param debut        heure d'arrivée, au format AAAA-MM-JJTHH:MM (heure locale), ex. "2026-10-13T18:30"
 * @param dureeMinutes durée du créneau, de 30 minutes à 24 heures
 */
public record ReservationRequete(Long placeId, String debut, Integer dureeMinutes) {
}
