package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Paiement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaiementRepository extends JpaRepository<Paiement, Long> {
}
