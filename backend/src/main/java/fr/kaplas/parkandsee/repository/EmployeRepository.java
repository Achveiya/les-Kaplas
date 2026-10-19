package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/**
 * SCRUM-26 - Les employés du parking : les comptes qui ne sont pas des conducteurs. Un second repository sur
 * {@link Utilisateur}, propre à l'allocation, pour ne pas toucher à {@link UtilisateurRepository}.
 */
public interface EmployeRepository extends JpaRepository<Utilisateur, Long> {

    List<Utilisateur> findByRoleInOrderByNomAscPrenomAsc(Collection<Role> roles);
}
