package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, Long> {
}
