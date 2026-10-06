package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.PaiementIndisponibleException;
import fr.kaplas.parkandsee.service.PaiementRefuseException;
import fr.kaplas.parkandsee.service.PaiementService;
import fr.kaplas.parkandsee.web.dto.ErreurPaiementDto;
import fr.kaplas.parkandsee.web.dto.PaiementDto;
import fr.kaplas.parkandsee.web.dto.PaiementRequete;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** US2 - API de paiement du stationnement. Le paiement est simulé : aucun débit réel. */
@RestController
@RequestMapping("/api/paiements")
public class PaiementController {

    private final PaiementService paiementService;
    private final AuthService authService;

    public PaiementController(PaiementService paiementService, AuthService authService) {
        this.paiementService = paiementService;
        this.authService = authService;
    }

    /**
     * POST /api/paiements { placeId, dureeMinutes, moyen, numeroCarte } : paie et démarre le stationnement.
     * POST /api/paiements { stationnementId, dureeMinutes, moyen, numeroCarte } : paie une prolongation.
     * 201 paiement accepté ; 402 refusé (avec le motif) ; 503 erreur technique ;
     * 409 place déjà prise, ou stationnement expiré ou terminé.
     * Le compte est facultatif (US16) : avec un jeton valide dans "Authorization: Bearer ...", le paiement est
     * rattaché au conducteur connecté ; sans jeton, c'est un paiement sans compte ; 401 si le jeton est
     * inconnu ou expiré.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaiementDto payer(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @Valid @RequestBody PaiementRequete requete) {
        return paiementService.payer(requete, authService.idUtilisateurSiConnecte(authorization));
    }

    /** GET /api/paiements/{id} : le reçu d'un paiement (montant, référence, stationnement payé). */
    @GetMapping("/{paiementId}")
    public PaiementDto paiement(@PathVariable Long paiementId) {
        return paiementService.trouver(paiementId);
    }

    @ExceptionHandler(PaiementRefuseException.class)
    @ResponseStatus(HttpStatus.PAYMENT_REQUIRED)
    public ErreurPaiementDto paiementRefuse(PaiementRefuseException exception) {
        return new ErreurPaiementDto("PAIEMENT_REFUSE", exception.getMessage());
    }

    @ExceptionHandler(PaiementIndisponibleException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ErreurPaiementDto paiementIndisponible(PaiementIndisponibleException exception) {
        return new ErreurPaiementDto("ERREUR_TECHNIQUE", exception.getMessage());
    }
}
