package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.ReleveOccupation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ReleveOccupationRepository extends JpaRepository<ReleveOccupation, Long> {

    /** US12 - Un passage de l'historisation a-t-il déjà eu lieu à cet instant ? (relance sans doublon) */
    boolean existsByDateReleve(LocalDateTime dateReleve);

    /**
     * US12 - L'occupation instant par instant sur la période [du, au[ : les zones de chaque passage additionnées,
     * pour un parking ou pour tous les parkings ({@code parkingId} null), du plus ancien au plus récent.
     */
    @Query("""
            select r.dateReleve as dateReleve, sum(r.places) as places, sum(r.libres) as libres,
                   sum(r.occupees) as occupees, sum(r.reservees) as reservees, sum(r.horsService) as horsService
            from ReleveOccupation r
            where r.dateReleve >= :du and r.dateReleve < :au
              and (:parkingId is null or r.zone.parking.id = :parkingId)
            group by r.dateReleve
            order by r.dateReleve
            """)
    List<OccupationReleve> occupationParReleve(@Param("parkingId") Long parkingId, @Param("du") LocalDateTime du,
                                               @Param("au") LocalDateTime au);
}
