package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.StatutPlace;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PlaceRepository extends JpaRepository<Place, Long> {

    List<Place> findByZoneIdOrderByNumeroAsc(Long zoneId);

    List<Place> findByZoneIdAndStatutOrderByNumeroAsc(Long zoneId, StatutPlace statut);

    @Query("""
            select p.zone.parking.id as cle, count(p) as total,
                   sum(case when p.statut = :libre then 1 else 0 end) as libres
            from Place p
            group by p.zone.parking.id
            """)
    List<CompteurPlaces> compterParParking(@Param("libre") StatutPlace libre);

    @Query("""
            select p.zone.id as cle, count(p) as total,
                   sum(case when p.statut = :libre then 1 else 0 end) as libres
            from Place p
            where p.zone.parking.id = :parkingId
            group by p.zone.id
            """)
    List<CompteurPlaces> compterParZone(@Param("parkingId") Long parkingId, @Param("libre") StatutPlace libre);
}
