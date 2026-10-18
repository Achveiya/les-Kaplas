package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.StatutReservation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
