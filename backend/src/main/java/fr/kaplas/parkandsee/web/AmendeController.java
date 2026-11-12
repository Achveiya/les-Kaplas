package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.MoyenPaiement;
import fr.kaplas.parkandsee.service.AmendeException;
import fr.kaplas.parkandsee.service.AmendeService;
import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.PaiementIndisponibleException;
import fr.kaplas.parkandsee.service.PaiementRefuseException;
import fr.kaplas.parkandsee.web.dto.ErreurReservationDto;
import fr.kaplas.parkandsee.web.dto.InfractionDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Amendes du conducteur connecté (401 sans session) :
 * - GET  /api/amendes : ses amendes, de la plus récente à la plus ancienne ;
 * - POST /api/amendes/{id}/paiement { moyen, numeroCarte } : paie une amende ; 200 avec l'amende payée ;
 *   402 carte refusée ; 404 amende inconnue ou d'un autre conducteur ; 409 déjà payée, contestée ou annulée.
 */
@RestController
@RequestMapping("/api/amendes")
public class AmendeController {

    /** Corps du paiement d'une amende ; le numéro de carte n'est jamais journalisé. */
    public record PaiementAmende(MoyenPaiement moyen, String numeroCarte) {
        @Override
        public String toString() {
            return "PaiementAmende[moyen=" + moyen + ", numeroCarte=" + (numeroCarte == null ? "absent" : "masqué") + "]";
        }
    }

    private final AmendeService amendeService;
    private final AuthService authService;

    public AmendeController(AmendeService amendeService, AuthService authService) {
        this.amendeService = amendeService;
        this.authService = authService;
    }

    @GetMapping
    public List<InfractionDto> mesAmendes(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return amendeService.amendesDe(authService.idUtilisateurConnecte(authorization));
    }

    @PostMapping("/{infractionId}/paiement")
    public InfractionDto payer(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                               @PathVariable Long infractionId, @RequestBody PaiementAmende corps) {
        return amendeService.payer(infractionId, authService.idUtilisateurConnecte(authorization), corps.moyen(), corps.numeroCarte());
    }

    @ExceptionHandler(AmendeException.class)
    public ResponseEntity<ErreurReservationDto> erreur(AmendeException e) {
        return ResponseEntity.status(e.getStatut()).body(new ErreurReservationDto(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler(PaiementRefuseException.class)
    public ResponseEntity<ErreurReservationDto> refuse(PaiementRefuseException e) {
        return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED).body(new ErreurReservationDto("PAIEMENT_REFUSE", e.getMessage()));
    }

    @ExceptionHandler(PaiementIndisponibleException.class)
    public ResponseEntity<ErreurReservationDto> indisponible(PaiementIndisponibleException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ErreurReservationDto("ERREUR_TECHNIQUE", e.getMessage()));
    }
}
