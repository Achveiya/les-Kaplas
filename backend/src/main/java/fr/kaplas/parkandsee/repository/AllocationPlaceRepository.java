package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.Collection;

public interface AllocationPlaceRepository extends JpaRepository<AllocationPlace, Long> {

    /** Toutes les allocations, de la plus récente à la plus ancienne, avec ce qu'il faut pour les afficher. */
    @EntityGraph(attributePaths = {"place", "place.zone", "place.zone.parking", "employe", "attribueePar"})
    @Query("select a from AllocationPlace a order by a.debut desc, a.id desc")
    List<AllocationPlace> toutes();

    /** SCRUM-78 - Les allocations d'un employé qui se terminent après {@code depuis}, pour son calendrier. */
    @EntityGraph(attributePaths = {"place", "place.zone", "place.zone.parking"})
    @Query("select a from AllocationPlace a where a.employe.id = :employeId and a.fin > :depuis order by a.debut, a.id")
    List<AllocationPlace> deLEmployeDepuis(@Param("employeId") Long employeId, @Param("depuis") LocalDateTime depuis);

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

    /**
     * SCRUM-65 - Les places allouées à un employé à l'instant donné (allocation non révoquée, commencée et pas
     * finie) : elles ne sont pas disponibles pour les autres usagers.
     */
    @Query("""
            select a.place.id from AllocationPlace a
            where a.revoqueeLe is null and a.debut <= :maintenant and a.fin > :maintenant
            """)
    Set<Long> placesAlloueesA(@Param("maintenant") LocalDateTime maintenant);

    /**
     * SCRUM-65 - Par parking, le nombre de places libres (statut LIBRE, des types demandés) mais allouées à un employé
     * à l'instant donné : elles sont retirées des places libres de l'API de disponibilité.
     */
    @Query("""
            select a.place.zone.parking.id as cle, count(a) as total, count(a) as libres
            from AllocationPlace a
            where a.revoqueeLe is null and a.debut <= :maintenant and a.fin > :maintenant
              and a.place.statut = :libre and a.place.type in :types
            group by a.place.zone.parking.id
            """)
    List<CompteurPlaces> libresAlloueesParParking(@Param("maintenant") LocalDateTime maintenant,
                                                  @Param("libre") StatutPlace libre,
                                                  @Param("types") Collection<TypePlace> types);

    /** SCRUM-65 - Idem, par zone (toutes les zones, ou celles d'un parking si {@code parkingId} n'est pas null). */
    @Query("""
            select a.place.zone.id as cle, count(a) as total, count(a) as libres
            from AllocationPlace a
            where a.revoqueeLe is null and a.debut <= :maintenant and a.fin > :maintenant
              and a.place.statut = :libre and (:parkingId is null or a.place.zone.parking.id = :parkingId)
            group by a.place.zone.id
            """)
    List<CompteurPlaces> libresAlloueesParZone(@Param("maintenant") LocalDateTime maintenant,
                                               @Param("libre") StatutPlace libre,
                                               @Param("parkingId") Long parkingId);
}
