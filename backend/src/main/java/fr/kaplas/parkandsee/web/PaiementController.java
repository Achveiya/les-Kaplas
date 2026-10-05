package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.service.PaiementIndisponibleException;
import fr.kaplas.parkandsee.service.PaiementRefuseException;
import fr.kaplas.parkandsee.service.PaiementService;
import fr.kaplas.parkandsee.web.dto.ErreurPaiementDto;
import fr.kaplas.parkandsee.web.dto.PaiementDto;
import fr.kaplas.parkandsee.web.dto.PaiementRequete;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** US2 - API de paiement du stationnement. Le paiement est simulé : aucun débit réel. */
@RestController
@RequestMapping("/api/paiements")
public class PaiementController {

    private final PaiementService paiementService;

    public PaiementController(PaiementService paiementService) {
        this.paiementService = paiementService;
    }

    /**
     * POST /api/paiements { placeId, dureeMinutes, moyen, numeroCarte } : paie et démarre le stationnement.
     * POST /api/paiements { stationnementId, dureeMinutes, moyen, numeroCarte } : paie une prolongation.
     * 201 paiement accepté ; 402 refusé (avec le motif) ; 503 erreur technique ;
     * 409 place déjà prise, ou stationnement expiré ou terminé.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaiementDto payer(@Valid @RequestBody PaiementRequete requete) {
        return paiementService.payer(requete);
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
