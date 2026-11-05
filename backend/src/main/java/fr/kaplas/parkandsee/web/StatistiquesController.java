package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.StatistiquesException;
import fr.kaplas.parkandsee.service.StatistiquesService;
import fr.kaplas.parkandsee.web.dto.ErreurStatistiquesDto;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAnalytiqueDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Jira US13 - Tableau de bord analytique, réservé aux gestionnaires ("Authorization: Bearer ...") : 401 sans session,
 * 403 pour un conducteur ou un agent.
 */
@RestController
@RequestMapping("/api/statistiques")
public class StatistiquesController {

    private final StatistiquesService statistiquesService;
    private final AuthService authService;

    public StatistiquesController(StatistiquesService statistiquesService, AuthService authService) {
        this.statistiquesService = statistiquesService;
        this.authService = authService;
    }

    /**
     * GET /api/statistiques/tableau-de-bord?du=AAAA-MM-JJ&au=AAAA-MM-JJ&parkingId= : taux d'occupation moyen, pics
     * d'affluence et taux d'infractions de la période (jours inclus ; par défaut les 7 derniers jours), pour un parking
     * ou pour tous. 400 PERIODE_INVALIDE ; 404 PARKING_INCONNU.
     */
    @GetMapping("/tableau-de-bord")
    public TableauDeBordAnalytiqueDto tableauDeBord(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam(required = false) String du,
            @RequestParam(required = false) String au,
            @RequestParam(required = false) Long parkingId) {
        authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return statistiquesService.tableauDeBord(du, au, parkingId);
    }

    @ExceptionHandler(StatistiquesException.class)
    public ResponseEntity<ErreurStatistiquesDto> erreur(StatistiquesException exception) {
        return ResponseEntity.status(exception.getStatut())
                .body(new ErreurStatistiquesDto(exception.getCode(), exception.getMessage()));
    }
}
