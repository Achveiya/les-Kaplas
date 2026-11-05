package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.ControleException;
import fr.kaplas.parkandsee.service.OccupationService;
import fr.kaplas.parkandsee.web.dto.ErreurControleDto;
import fr.kaplas.parkandsee.web.dto.HistoriqueOccupationDto;
import fr.kaplas.parkandsee.web.dto.HistoriquePlaceDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * US12 - Écrans du gestionnaire : suivi de l'occupation des places dans le temps, par parking et par place. Réservé aux gestionnaires :
 * 401 sans session, 403 pour un agent ou un conducteur.
 */
@RestController
@RequestMapping("/api/gestionnaire")
public class GestionnaireController {

    private final OccupationService occupationService;
    private final AuthService authService;

    public GestionnaireController(OccupationService occupationService, AuthService authService) {
        this.occupationService = occupationService;
        this.authService = authService;
    }

    /**
     * GET /api/gestionnaire/occupation?parkingId=&du=&au= : l'évolution de l'occupation d'un parking (de tous sans
     * parkingId) sur la période, jours AAAA-MM-JJ inclus (7 derniers jours par défaut, 366 jours au plus).
     * 400 date ou période invalide ; 404 parking inconnu.
     */
    @GetMapping("/occupation")
    public HistoriqueOccupationDto occupation(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam(required = false) Long parkingId,
            @RequestParam(required = false) String du,
            @RequestParam(required = false) String au) {
        authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return occupationService.historique(parkingId, du, au);
    }

    /**
     * GET /api/gestionnaire/places/{placeId}/historique?du=&au= : les périodes de statut successives d'une place sur
     * la période, jours AAAA-MM-JJ inclus (7 derniers jours par défaut, 31 jours au plus).
     * 400 date ou période invalide ; 404 place inconnue.
     */
    @GetMapping("/places/{placeId}/historique")
    public HistoriquePlaceDto historiquePlace(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long placeId,
            @RequestParam(required = false) String du,
            @RequestParam(required = false) String au) {
        authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return occupationService.historiquePlace(placeId, du, au, LocalDateTime.now());
    }

    @ExceptionHandler(ControleException.class)
    public ResponseEntity<ErreurControleDto> erreur(ControleException exception) {
        return ResponseEntity.status(exception.getStatut())
                .body(new ErreurControleDto(exception.getCode(), exception.getMessage()));
    }
}
