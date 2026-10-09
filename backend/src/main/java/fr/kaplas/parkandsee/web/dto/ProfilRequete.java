package fr.kaplas.parkandsee.web.dto;

/** Corps de PATCH /api/auth/moi : le prénom, le nom et l'e-mail du compte. */
public record ProfilRequete(String prenom, String nom, String email) {
}
