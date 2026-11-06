package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.HistoriqueRegleAcces;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoriqueRegleAccesRepository extends JpaRepository<HistoriqueRegleAcces, Long> {

    @EntityGraph(attributePaths = {"auteur"})
    List<HistoriqueRegleAcces> findByZoneIdOrderByFaitLeDescIdDesc(Long zoneId);
}
