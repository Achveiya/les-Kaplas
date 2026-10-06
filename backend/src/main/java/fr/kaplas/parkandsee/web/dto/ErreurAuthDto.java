package fr.kaplas.parkandsee.web.dto;

/** Corps des réponses d'erreur de /api/auth : un code stable et un message destiné à l'utilisateur. */
public record ErreurAuthDto(String code, String message) {
}
