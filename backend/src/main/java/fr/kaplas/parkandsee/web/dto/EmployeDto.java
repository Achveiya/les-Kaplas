package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;

/** SCRUM-26 - Un employé du parking à qui le gestionnaire peut allouer une place. */
public record EmployeDto(Long id, String prenom, String nom, String email, Role role) {

    public static EmployeDto depuis(Utilisateur utilisateur) {
        return new EmployeDto(utilisateur.getId(), utilisateur.getPrenom(), utilisateur.getNom(),
                utilisateur.getEmail(), utilisateur.getRole());
    }
}
