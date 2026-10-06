package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Stationnement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StationnementRepository extends JpaRepository<Stationnement, Long> {
}
