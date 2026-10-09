package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;

/** Le compte tel qu'il est renvoyé au navigateur : jamais le mot de passe ni son hachage. */
public record UtilisateurDto(Long id, String prenom, String nom, String email, Role role) {

    public static UtilisateurDto depuis(Utilisateur utilisateur) {
        return new UtilisateurDto(utilisateur.getId(), utilisateur.getPrenom(), utilisateur.getNom(),
                utilisateur.getEmail(), utilisateur.getRole());
    }
}
