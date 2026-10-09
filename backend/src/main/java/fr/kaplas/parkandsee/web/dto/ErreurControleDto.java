package fr.kaplas.parkandsee.web.dto;

/** Corps des réponses d'erreur de /api/controle : un code stable et un message destiné à l'agent. */
public record ErreurControleDto(String code, String message) {
}
