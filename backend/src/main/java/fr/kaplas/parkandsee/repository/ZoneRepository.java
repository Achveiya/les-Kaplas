package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Zone;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ZoneRepository extends JpaRepository<Zone, Long> {

    List<Zone> findByParkingIdOrderByNiveauAscCodeAsc(Long parkingId);

    /** Toutes les zones, ou celles d'un parking, avec leur parking chargé dans la même requête (US14). */
    @Query("""
            select z from Zone z join fetch z.parking p
            where :parkingId is null or p.id = :parkingId
            order by p.nom, z.niveau, z.code
            """)
    List<Zone> trouverAvecParking(@Param("parkingId") Long parkingId);
}
