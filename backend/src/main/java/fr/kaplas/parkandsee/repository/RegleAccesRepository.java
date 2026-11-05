package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.RegleAcces;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RegleAccesRepository extends JpaRepository<RegleAcces, Long> {
    List<RegleAcces> findByZoneIdAndActiveTrue(Long zoneId);
}