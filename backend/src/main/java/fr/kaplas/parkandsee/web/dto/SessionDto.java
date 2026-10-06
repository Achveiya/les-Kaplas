package fr.kaplas.parkandsee.web.dto;

import java.time.LocalDateTime;

/** Réponse à l'inscription et à la connexion : le jeton de session, à renvoyer dans l'en-tête Authorization. */
public record SessionDto(String jeton, LocalDateTime expireLe, UtilisateurDto utilisateur) {
}
