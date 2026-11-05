package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, Long> {

    Optional<Utilisateur> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** US15 - Le compte relié à ce compte professionnel (claim {@code sub} du fournisseur d'identité). */
    Optional<Utilisateur> findBySsoSujet(String ssoSujet);
}
