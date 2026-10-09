package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Stationnement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StationnementRepository extends JpaRepository<Stationnement, Long> {

    /** Tous les stationnements d'un véhicule (US10 : contrôle par la plaque). */
    List<Stationnement> findByVehiculeId(Long vehiculeId);
}
