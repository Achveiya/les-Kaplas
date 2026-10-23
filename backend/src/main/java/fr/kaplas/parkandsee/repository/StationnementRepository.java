package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

import java.util.List;

public interface StationnementRepository extends JpaRepository<Stationnement, Long> {

    /** Tous les stationnements d'un véhicule (US10 : contrôle par la plaque). */
    List<Stationnement> findByVehiculeId(Long vehiculeId);

    /**
     * Tableau de bord de l'agent : les stationnements expirés (fin prévue dépassée, pas terminés) à contrôler, du plus
     * ancien dépassement au plus récent. Sont exclus ceux déjà verbalisés pour dépassement (hors infraction annulée) et
     * ceux dont le véhicule a repris un stationnement valide. Véhicule, place, zone et parking sont chargés avec.
     */
    @Query("""
            select s from Stationnement s
            join fetch s.vehicule join fetch s.place p join fetch p.zone z join fetch z.parking
            where s.statut = :enCours and s.finPrevue <= :maintenant
              and not exists (select i.id from Infraction i
                              where i.stationnement = s and i.motif = :motif and i.statut <> :annulee)
              and not exists (select s2.id from Stationnement s2
                              where s2.vehicule = s.vehicule and s2.statut = :enCours and s2.finPrevue > :maintenant)
            order by s.finPrevue
            """)
    List<Stationnement> expiresAControler(@Param("maintenant") LocalDateTime maintenant,
                                          @Param("enCours") StatutStationnement enCours,
                                          @Param("motif") MotifInfraction motif,
                                          @Param("annulee") StatutInfraction annulee);

    /**
     * Jira US13 - Tableau de bord analytique : les stationnements qui occupent une place pendant [debut, fin[, sur un
     * parking ou sur tous ({@code parkingId} null). La fin d'occupation est la sortie réelle quand elle est connue,
     * sinon la fin prévue payée. Place et zone sont chargées avec, pour répartir l'occupation par zone.
     */
    @Query("""
            select s from Stationnement s
            join fetch s.place p join fetch p.zone z
            where s.debut < :fin
              and coalesce(s.finReelle, s.finPrevue) > :debut
              and (:parkingId is null or z.parking.id = :parkingId)
            """)
    List<Stationnement> occupantLaPeriode(@Param("debut") LocalDateTime debut, @Param("fin") LocalDateTime fin,
                                          @Param("parkingId") Long parkingId);
}
