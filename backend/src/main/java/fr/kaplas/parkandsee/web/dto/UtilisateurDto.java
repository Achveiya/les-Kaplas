package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.service.SsoService;

/**
 * Le compte tel qu'il est renvoyé au navigateur : jamais le mot de passe ni son hachage.
 *
 * @param motDePasseDefini faux pour un compte créé par SSO qui n'a pas encore de mot de passe de secours (US15) : « Mon
 *                         compte » lui propose d'en définir un, sans ancien mot de passe
 */
public record UtilisateurDto(Long id, String prenom, String nom, String email, Role role, boolean motDePasseDefini) {

    public static UtilisateurDto depuis(Utilisateur utilisateur) {
        return new UtilisateurDto(utilisateur.getId(), utilisateur.getPrenom(), utilisateur.getNom(),
                utilisateur.getEmail(), utilisateur.getRole(),
                !SsoService.SANS_MOT_DE_PASSE.equals(utilisateur.getMotDePasseHash()));
    }
}
