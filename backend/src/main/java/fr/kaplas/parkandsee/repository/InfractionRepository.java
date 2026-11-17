package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutTransmission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InfractionRepository extends JpaRepository<Infraction, Long>, JpaSpecificationExecutor<Infraction> {

    /**
     * Historique filtré et paginé (US14). Zone, parking, place, véhicule et agent sont chargés dans la même requête :
     * une page de 20 infractions se lit en une requête (plus le comptage), sans requête par ligne.
     */
    @Override
    @EntityGraph(attributePaths = {"zone", "zone.parking", "place", "vehicule", "agent"})
    Page<Infraction> findAll(Specification<Infraction> specification, Pageable pageable);

    /** Nombre d'infractions par zone et par motif sur une période [du, au[, avec la date de la plus récente. */
    @Query("""
            select i.zone.id as zoneId, i.motif as motif, count(i) as total, max(i.dateInfraction) as derniere
            from Infraction i
            where i.dateInfraction >= :du and i.dateInfraction < :au
            group by i.zone.id, i.motif
            """)
    List<CompteurInfractions> compterParZoneEtMotif(@Param("du") LocalDateTime du, @Param("au") LocalDateTime au);

    /** Une infraction avec tout ce qu'il faut pour l'afficher ou la transmettre (US13). */
    @EntityGraph(attributePaths = {"zone", "zone.parking", "place", "vehicule", "agent", "stationnement"})
    Optional<Infraction> findAvecDetailsById(Long id);

    /** US13 - Un stationnement expiré n'est verbalisé qu'une fois pour un même motif (hors infraction annulée). */
    boolean existsByStationnementIdAndMotifAndStatutNot(Long stationnementId, MotifInfraction motif,
                                                        StatutInfraction statut);

    /** US13 - Même plaque et même motif depuis peu : double saisie (hors infraction annulée). */
    boolean existsByImmatriculationAndMotifAndDateInfractionAfterAndStatutNot(String immatriculation,
                                                                             MotifInfraction motif,
                                                                             LocalDateTime depuis,
                                                                             StatutInfraction statut);

    /**
     * US13 - Infractions à renvoyer à l'API distante : en attente, jamais tentées ou dont la dernière tentative est
     * antérieure à {@code avant}, des plus anciennes aux plus récentes.
     */
    @Query("""
            select i.id from Infraction i
            where i.statutTransmission = :statut
              and (i.derniereTentative is null or i.derniereTentative < :avant)
            order by i.id
            """)
    List<Long> aRelancer(@Param("statut") StatutTransmission statut, @Param("avant") LocalDateTime avant,
                         Pageable pageable);

    /**
     * Tableau de bord : nombre et montant des infractions relevées par un agent depuis {@code depuis} (hors annulées).
     * Le montant est null s'il n'y en a aucune.
     */
    @Query("""
            select count(i) as nombre, sum(i.montant) as montant
            from Infraction i
            where i.agent.id = :agentId and i.dateInfraction >= :depuis and i.statut <> :annulee
            """)
    ResumeInfractions resumer(@Param("agentId") Long agentId, @Param("depuis") LocalDateTime depuis,
                              @Param("annulee") StatutInfraction annulee);

    /** Tableau de bord : infractions relevées par toute l'équipe depuis {@code depuis} (hors annulées). */
    long countByDateInfractionGreaterThanEqualAndStatutNot(LocalDateTime depuis, StatutInfraction statut);

    /** Tableau de bord : les infractions d'un agent dont l'envoi au service distant est à reprendre. */
    long countByAgentIdAndStatutTransmissionIn(Long agentId, Collection<StatutTransmission> statuts);

    List<Infraction> findTop5ByAgentIdAndStatutTransmissionInOrderByDateInfractionDesc(
            Long agentId, Collection<StatutTransmission> statuts);

    /**
     * Jira US13 - Tableau de bord analytique : les infractions relevées pendant [debut, fin[ (hors annulées), sur un
     * parking ou sur tous ({@code parkingId} null), avec leur zone.
     */
    @Query("""
            select i from Infraction i
            join fetch i.zone z
            where i.dateInfraction >= :debut and i.dateInfraction < :fin
              and i.statut <> :annulee
              and (:parkingId is null or z.parking.id = :parkingId)
            """)
    List<Infraction> releveesPendant(@Param("debut") LocalDateTime debut, @Param("fin") LocalDateTime fin,
                                     @Param("parkingId") Long parkingId, @Param("annulee") StatutInfraction annulee);

    /** Les amendes d'un conducteur : sur un véhicule qui lui appartient, ou sur un de ses stationnements. */
    @EntityGraph(attributePaths = {"zone", "zone.parking", "place", "agent", "vehicule"})
    @Query("""
            select i from Infraction i left join i.vehicule v left join i.stationnement s
            where v.proprietaire.id = :utilisateurId or s.utilisateur.id = :utilisateurId
            order by i.dateInfraction desc, i.id desc
            """)
    List<Infraction> amendesDe(@Param("utilisateurId") Long utilisateurId);
}
