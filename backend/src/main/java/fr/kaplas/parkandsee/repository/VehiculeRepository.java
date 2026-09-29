package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Vehicule;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VehiculeRepository extends JpaRepository<Vehicule, Long> {
}
