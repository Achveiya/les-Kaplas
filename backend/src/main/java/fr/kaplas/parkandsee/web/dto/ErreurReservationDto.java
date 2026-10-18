package fr.kaplas.parkandsee.web.dto;

/** Corps des réponses d'erreur de /api/reservations : un code stable et un message destiné au conducteur. */
public record ErreurReservationDto(String code, String message) {
}
