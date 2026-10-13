package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.TableauDeBordService;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAgentDto;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Écran d'accueil de l'agent (US11). Réservé aux agents et gestionnaires : 401 sans session, 403 pour un conducteur. */
@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final TableauDeBordService tableauDeBordService;
    private final AuthService authService;

    public AgentController(TableauDeBordService tableauDeBordService, AuthService authService) {
        this.tableauDeBordService = tableauDeBordService;
        this.authService = authService;
    }

    /**
     * GET /api/agent/tableau-de-bord : la journée de l'agent connecté (infractions relevées, montant, envois à
     * reprendre), les véhicules à contrôler (stationnement expiré, pas encore verbalisé) et l'occupation de chaque
     * parking et de chaque zone. Prévu pour être rafraîchi toutes les 30 secondes.
     */
    @GetMapping("/tableau-de-bord")
    public TableauDeBordAgentDto tableauDeBord(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        Long agentId = authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        return tableauDeBordService.pour(agentId);
    }
}
