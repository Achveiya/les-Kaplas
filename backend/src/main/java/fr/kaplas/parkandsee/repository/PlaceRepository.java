package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface PlaceRepository extends JpaRepository<Place, Long> {

    List<Place> findByZoneIdOrderByNumeroAsc(Long zoneId);

    List<Place> findByZoneIdAndStatutOrderByNumeroAsc(Long zoneId, StatutPlace statut);

    /** Comptage par parking, limité aux places des types demandés (tous les types pour ne pas filtrer). */
    @Query("""
            select p.zone.parking.id as cle, count(p) as total,
                   sum(case when p.statut = :libre then 1 else 0 end) as libres
            from Place p
            where p.type in :types
            group by p.zone.parking.id
            """)
    List<CompteurPlaces> compterParParking(@Param("libre") StatutPlace libre,
                                           @Param("types") Collection<TypePlace> types);

    @Query("""
            select p.zone.id as cle, count(p) as total,
                   sum(case when p.statut = :libre then 1 else 0 end) as libres
            from Place p
            where p.zone.parking.id = :parkingId
            group by p.zone.id
            """)
    List<CompteurPlaces> compterParZone(@Param("parkingId") Long parkingId, @Param("libre") StatutPlace libre);

    /** Tableau de bord de l'agent : nombre de places de chaque zone par statut (libre, occupée, réservée...). */
    @Query("""
            select p.zone.id as zoneId, p.statut as statut, count(p) as total
            from Place p
            group by p.zone.id, p.statut
            """)
    List<CompteurStatutPlaces> compterParZoneEtStatut();
}
