package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.ControleException;
import fr.kaplas.parkandsee.service.ControleService;
import fr.kaplas.parkandsee.web.dto.ControleDto;
import fr.kaplas.parkandsee.web.dto.ErreurControleDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** US10 - Contrôle de la conformité par un agent. Toutes les routes exigent la session d'un agent. */
@RestController
@RequestMapping("/api/controle")
public class ControleController {

    private final ControleService controleService;
    private final AuthService authService;

    public ControleController(ControleService controleService, AuthService authService) {
        this.controleService = controleService;
        this.authService = authService;
    }

    /**
     * GET /api/controle/verifier?plaque=AB-123-CD : le véhicule, son statut (EN_REGLE / EN_INFRACTION) et, en cas
     * d'infraction, le motif. 400 plaque mal saisie ; 404 véhicule inconnu ; 401 sans session ; 403 si le compte
     * connecté n'est ni agent ni gestionnaire.
     */
    @GetMapping("/verifier")
    public ControleDto verifier(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam(required = false) String plaque) {
        authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        return controleService.verifierPlaque(plaque);
    }

    @ExceptionHandler(ControleException.class)
    public ResponseEntity<ErreurControleDto> erreur(ControleException exception) {
        return ResponseEntity.status(exception.getStatut())
                .body(new ErreurControleDto(exception.getCode(), exception.getMessage()));
    }
}
