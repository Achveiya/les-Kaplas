package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.ConnexionCalendrier;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** SCRUM-77 - Connexions des comptes à leur calendrier professionnel. */
public interface ConnexionCalendrierRepository extends JpaRepository<ConnexionCalendrier, Long> {

    Optional<ConnexionCalendrier> findByUtilisateurId(Long utilisateurId);

    /** La connexion d'un flux, retrouvée par le hachage du jeton de son adresse. */
    @EntityGraph(attributePaths = {"utilisateur"})
    Optional<ConnexionCalendrier> findByJetonHash(String jetonHash);
}
