package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.service.StationnementService;
import fr.kaplas.parkandsee.web.dto.ProlongationRequete;
import fr.kaplas.parkandsee.web.dto.StationnementDto;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** US4 / US17 - API de suivi et de prolongation d'un stationnement. */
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

    /** PATCH /api/stationnements/{id}/prolonger { "minutes": 30 } : repousse la fin prévue ; 409 si expiré ou terminé. */
    @PatchMapping("/{stationnementId}/prolonger")
    public StationnementDto prolonger(@PathVariable Long stationnementId,
                                      @Valid @RequestBody ProlongationRequete requete) {
        return stationnementService.prolonger(stationnementId, requete.minutes());
    }
}
