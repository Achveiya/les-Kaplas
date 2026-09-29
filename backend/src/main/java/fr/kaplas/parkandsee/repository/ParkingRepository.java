package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Parking;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParkingRepository extends JpaRepository<Parking, Long> {
}
