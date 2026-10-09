package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Paiement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaiementRepository extends JpaRepository<Paiement, Long> {

    /** Les paiements rattachés à un compte, du plus récent au plus ancien. */
    List<Paiement> findByUtilisateurIdOrderByDatePaiementDescIdDesc(Long utilisateurId);
}
