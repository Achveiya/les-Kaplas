package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.StatutReservation;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    /** Les réservations d'un conducteur, de la plus récente à la plus ancienne, avec ce qu'il faut pour les afficher. */
    @EntityGraph(attributePaths = {"place", "place.zone", "place.zone.parking", "vehicule"})
    List<Reservation> findByUtilisateurIdOrderByCreeLeDescIdDesc(Long utilisateurId);

    /** Une réservation d'un conducteur donné : vide si elle n'existe pas ou appartient à quelqu'un d'autre. */
    @EntityGraph(attributePaths = {"place", "place.zone", "place.zone.parking", "vehicule"})
    Optional<Reservation> findByIdAndUtilisateurId(Long id, Long utilisateurId);

    /** La réservation qui tient une place (au plus une réservation confirmée par place). */
    Optional<Reservation> findFirstByPlaceIdAndStatutOrderByIdDesc(Long placeId, StatutReservation statut);

    /** Un conducteur a-t-il déjà une réservation en cours ? */
    boolean existsByUtilisateurIdAndStatutAndLimitePresentationAfter(Long utilisateurId, StatutReservation statut,
                                                                    LocalDateTime maintenant);

    boolean existsByReference(String reference);

    /** La place d'une réservation, sans charger la réservation (elle est lue après le verrouillage de la place). */
    @Query("select r.place.id from Reservation r where r.id = :id")
    Optional<Long> placeIdDe(@Param("id") Long reservationId);

    /** Idem, pour une réservation d'un conducteur donné. */
    @Query("select r.place.id from Reservation r where r.id = :id and r.utilisateur.id = :utilisateurId")
    Optional<Long> placeIdDe(@Param("id") Long reservationId, @Param("utilisateurId") Long utilisateurId);

    /**
     * US5 - Les réservations confirmées dont la limite de présentation est atteinte : à expirer. Les plus anciennes
     * d'abord ; {@code pageable} limite le nombre traité à chaque passage.
     */
    @Query("""
            select r.id from Reservation r
            where r.statut = :confirmee and r.limitePresentation <= :maintenant
            order by r.limitePresentation, r.id
            """)
    List<Long> echues(@Param("confirmee") StatutReservation confirmee, @Param("maintenant") LocalDateTime maintenant,
                      Pageable pageable);
}
