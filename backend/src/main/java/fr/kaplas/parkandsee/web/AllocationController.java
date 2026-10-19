package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.service.AllocationException;
import fr.kaplas.parkandsee.service.AllocationService;
import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.web.dto.AllocationDto;
import fr.kaplas.parkandsee.web.dto.AllocationRequete;
import fr.kaplas.parkandsee.web.dto.EmployeDto;
import fr.kaplas.parkandsee.web.dto.ErreurAllocationDto;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * SCRUM-26 - Allocation des places aux employés. Toutes les routes sont réservées aux gestionnaires
 * ("Authorization: Bearer ...") : 401 sans session, 403 pour un conducteur ou un agent.
 */
@RestController
@RequestMapping("/api/allocations")
public class AllocationController {

    private final AllocationService allocationService;
    private final AuthService authService;

    public AllocationController(AllocationService allocationService, AuthService authService) {
        this.allocationService = allocationService;
        this.authService = authService;
    }

    /**
     * POST /api/allocations { placeId, employeId, debut, fin } : alloue la place à l'employé pour la période et le
     * prévient. 201 avec l'allocation ; 400 période, place ou employé invalide ; 404 place ou employé inconnu ;
     * 409 place hors service ou déjà allouée sur la période.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AllocationDto allouer(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody AllocationRequete requete) {
        Long gestionnaireId = authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return allocationService.allouer(requete, gestionnaireId);
    }

    /**
     * GET /api/allocations?parkingId= : les allocations, de la plus récente à la plus ancienne, avec leur statut
     * (A_VENIR, EN_COURS, TERMINEE, REVOQUEE) ; limitées aux places d'un parking si {@code parkingId} est donné.
     */
    @GetMapping
    public List<AllocationDto> allocations(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam(required = false) Long parkingId) {
        authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return allocationService.lister(parkingId);
    }

    /** GET /api/allocations/employes : les employés à qui une place peut être allouée (agents et gestionnaires). */
    @GetMapping("/employes")
    public List<EmployeDto> employes(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return allocationService.employes();
    }

    /** GET /api/allocations/{id} : une allocation ; 404 si elle n'existe pas. */
    @GetMapping("/{allocationId}")
    public AllocationDto allocation(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long allocationId) {
        authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return allocationService.trouver(allocationId);
    }

    /**
     * DELETE /api/allocations/{id} : révoque l'allocation et prévient l'employé. 200 avec l'allocation révoquée ;
     * 404 si elle n'existe pas ; 409 si elle est déjà révoquée ou terminée.
     */
    @DeleteMapping("/{allocationId}")
    public AllocationDto revoquer(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long allocationId) {
        authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return allocationService.revoquer(allocationId);
    }

    @ExceptionHandler(AllocationException.class)
    public ResponseEntity<ErreurAllocationDto> erreur(AllocationException exception) {
        return ResponseEntity.status(exception.getStatut())
                .body(new ErreurAllocationDto(exception.getCode(), exception.getMessage()));
    }
}
