package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.PaiementIndisponibleException;
import fr.kaplas.parkandsee.service.PaiementRefuseException;
import fr.kaplas.parkandsee.service.PaiementService;
import fr.kaplas.parkandsee.service.ReservationException;
import fr.kaplas.parkandsee.service.ReservationService;
import fr.kaplas.parkandsee.web.dto.ErreurReservationDto;
import fr.kaplas.parkandsee.web.dto.PaiementDto;
import fr.kaplas.parkandsee.web.dto.ReservationDto;
import fr.kaplas.parkandsee.web.dto.ReservationRequete;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * US5 - Réservation d'une place à l'avance. Toutes les routes exigent la session du conducteur
 * ("Authorization: Bearer ...") : 401 sinon. Un conducteur ne voit et n'annule que ses propres réservations.
 */
@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final ReservationService reservationService;
    private final AuthService authService;
    private final PaiementService paiementService;

    public ReservationController(ReservationService reservationService, AuthService authService,
                                 PaiementService paiementService) {
        this.reservationService = reservationService;
        this.authService = authService;
        this.paiementService = paiementService;
    }

    /**
     * POST /api/reservations/{id}/arrivee : le conducteur est arrivé ; le stationnement démarre jusqu'à la fin du
     * créneau déjà payé. 201 avec le reçu ; 409 réservation clôturée, non payée ou arrivée plus de 15 min en avance.
     */
    @PostMapping("/{reservationId}/arrivee")
    @ResponseStatus(HttpStatus.CREATED)
    public PaiementDto arriver(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long reservationId) {
        return paiementService.arriver(reservationId, authService.idUtilisateurConnecte(authorization));
    }

    @ExceptionHandler(PaiementRefuseException.class)
    public ResponseEntity<ErreurReservationDto> paiementRefuse(PaiementRefuseException exception) {
        return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
                .body(new ErreurReservationDto("PAIEMENT_REFUSE", exception.getMessage()));
    }

    @ExceptionHandler(PaiementIndisponibleException.class)
    public ResponseEntity<ErreurReservationDto> paiementIndisponible(PaiementIndisponibleException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ErreurReservationDto("ERREUR_TECHNIQUE", exception.getMessage()));
    }

    /**
     * POST /api/reservations { placeId, debut, dureeMinutes, moyen, numeroCarte } : paie et réserve la place sur le créneau. 201 avec la
     * confirmation (référence, créneau, limite de présentation) ; la place passe au statut "réservée".
     * 400 créneau invalide ; 403 compte agent ou gestionnaire (la réservation est faite pour les conducteurs) ;
     * 404 place inconnue ; 409 place indisponible ou réservation déjà en cours.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationDto reserver(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody ReservationRequete requete) {
        return reservationService.reserver(requete, authService.idUtilisateurConnecte(authorization));
    }

    /** GET /api/reservations : les réservations du conducteur connecté, de la plus récente à la plus ancienne. */
    @GetMapping
    public List<ReservationDto> mesReservations(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return reservationService.lister(authService.idUtilisateurConnecte(authorization));
    }

    /** GET /api/reservations/{id} : une réservation du conducteur connecté ; 404 si elle n'est pas la sienne. */
    @GetMapping("/{reservationId}")
    public ReservationDto reservation(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long reservationId) {
        return reservationService.trouver(reservationId, authService.idUtilisateurConnecte(authorization));
    }

    /**
     * DELETE /api/reservations/{id} : annule la réservation avant son expiration ; la place redevient libre.
     * 200 avec la réservation annulée ; 409 si elle est déjà annulée, utilisée ou expirée.
     */
    @DeleteMapping("/{reservationId}")
    public ReservationDto annuler(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long reservationId) {
        return reservationService.annuler(reservationId, authService.idUtilisateurConnecte(authorization));
    }

    @ExceptionHandler(ReservationException.class)
    public ResponseEntity<ErreurReservationDto> erreur(ReservationException exception) {
        return ResponseEntity.status(exception.getStatut())
                .body(new ErreurReservationDto(exception.getCode(), exception.getMessage()));
    }
}
