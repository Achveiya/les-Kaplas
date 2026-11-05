package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.PhotoInfraction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PhotoInfractionRepository extends JpaRepository<PhotoInfraction, Long> {

    Optional<PhotoInfraction> findByInfractionId(Long infractionId);
}
