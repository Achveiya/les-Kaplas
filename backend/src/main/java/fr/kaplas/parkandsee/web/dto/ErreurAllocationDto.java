package fr.kaplas.parkandsee.web.dto;

/** Corps des réponses d'erreur de /api/allocations : un code stable et un message destiné au gestionnaire. */
public record ErreurAllocationDto(String code, String message) {
}
