package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.ChangementStatutPlace;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ChangementStatutPlaceRepository extends JpaRepository<ChangementStatutPlace, Long> {

    /** US12 - Le dernier changement d'une place à {@code date} ou avant : son statut à cet instant. */
    Optional<ChangementStatutPlace> findFirstByPlaceIdAndDateChangementLessThanEqualOrderByDateChangementDescIdDesc(
            Long placeId, LocalDateTime date);

    /** US12 - Les changements d'une place sur ]du, au[, du plus ancien au plus récent. */
    List<ChangementStatutPlace> findByPlaceIdAndDateChangementGreaterThanAndDateChangementLessThanOrderByDateChangementAscIdAsc(
            Long placeId, LocalDateTime du, LocalDateTime au);
}
