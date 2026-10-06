package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Zone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ZoneRepository extends JpaRepository<Zone, Long> {

    List<Zone> findByParkingIdOrderByNiveauAscCodeAsc(Long parkingId);
}
