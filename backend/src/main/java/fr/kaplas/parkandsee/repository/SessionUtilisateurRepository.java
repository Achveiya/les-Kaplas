package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.SessionUtilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SessionUtilisateurRepository extends JpaRepository<SessionUtilisateur, Long> {

    Optional<SessionUtilisateur> findByJetonHash(String jetonHash);

    List<SessionUtilisateur> findByUtilisateurId(Long utilisateurId);
}
