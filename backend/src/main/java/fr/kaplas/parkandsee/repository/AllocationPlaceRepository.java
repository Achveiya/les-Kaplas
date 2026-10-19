package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.AllocationPlace;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AllocationPlaceRepository extends JpaRepository<AllocationPlace, Long> {

    /** Toutes les allocations, de la plus récente à la plus ancienne, avec ce qu'il faut pour les afficher. */
    @EntityGraph(attributePaths = {"place", "place.zone", "place.zone.parking", "employe", "attribueePar"})
    @Query("select a from AllocationPlace a order by a.debut desc, a.id desc")
    List<AllocationPlace> toutes();

    /** Les allocations des places d'un parking, de la plus récente à la plus ancienne. */
    @EntityGraph(attributePaths = {"place", "place.zone", "place.zone.parking", "employe", "attribueePar"})
    @Query("""
            select a from AllocationPlace a
            where a.place.zone.parking.id = :parkingId
            order by a.debut desc, a.id desc
            """)
    List<AllocationPlace> duParking(@Param("parkingId") Long parkingId);

    /** Une allocation avec ce qu'il faut pour l'afficher ; vide si elle n'existe pas. */
    @EntityGraph(attributePaths = {"place", "place.zone", "place.zone.parking", "employe", "attribueePar"})
    @Query("select a from AllocationPlace a where a.id = :id")
    Optional<AllocationPlace> charger(@Param("id") Long id);

    /** La place d'une allocation, sans charger l'allocation (elle est lue après le verrouillage de la place). */
    @Query("select a.place.id from AllocationPlace a where a.id = :id")
    Optional<Long> placeIdDe(@Param("id") Long allocationId);

    /**
     * Le nombre d'allocations non révoquées de la place dont la période chevauche [debut, fin[ : deux périodes se
     * chevauchent si chacune commence avant que l'autre ne finisse, donc une allocation qui commence à l'heure exacte
     * où une autre finit ne la chevauche pas.
     */
    @Query("""
            select count(a) from AllocationPlace a
            where a.place.id = :placeId and a.revoqueeLe is null
              and a.debut < :fin and a.fin > :debut
            """)
    long compterChevauchements(@Param("placeId") Long placeId, @Param("debut") LocalDateTime debut,
                               @Param("fin") LocalDateTime fin);
}
