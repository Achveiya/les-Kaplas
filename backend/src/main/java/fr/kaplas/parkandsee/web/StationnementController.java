package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.service.StationnementService;
import fr.kaplas.parkandsee.web.dto.StationnementDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** US4 - API de suivi d'un stationnement. Sa prolongation passe par POST /api/paiements. */
@RestController
@RequestMapping("/api/stationnements")
public class StationnementController {

    private final StationnementService stationnementService;

    public StationnementController(StationnementService stationnementService) {
        this.stationnementService = stationnementService;
    }

    /** GET /api/stationnements/{id} : place, véhicule, début, fin prévue et statut (EN_COURS / EXPIRE / TERMINE). */
    @GetMapping("/{stationnementId}")
    public StationnementDto stationnement(@PathVariable Long stationnementId) {
        return stationnementService.trouver(stationnementId);
    }
}
