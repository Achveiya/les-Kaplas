package fr.kaplas.parkandsee.web.dto;

/** Corps des réponses d'erreur de /api/statistiques : un code stable et un message destiné au gestionnaire. */
public record ErreurStatistiquesDto(String code, String message) {
}
