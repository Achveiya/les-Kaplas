/**
 * Controller REST : Gestion des règles d'accès par zone
 * User Story : US14 – Règles de contrôle d'accès par zone (SCRUM-72)
 * 
 * Expose les endpoints d'API REST pour l'administration des règles d'accès par zone :
 * - GET    /api/zones/{zoneId}/regles : Lister les règles actives d'une zone.
 * - POST   /api/zones/{zoneId}/regles : Créer une nouvelle règle de restriction d'accès.
 * - DELETE /api/zones/{zoneId}/regles/{regleId} : Désactiver une règle existante.
 */
package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.RegleAcces;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.RegleAccesRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.web.dto.RegleAccesDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/zones/{zoneId}/regles")
public class RegleAccesController {

    @Autowired
    private RegleAccesRepository regleAccesRepository;

    @Autowired
    private ZoneRepository zoneRepository;

    @GetMapping
    public List<RegleAccesDto> listerRegles(@PathVariable Long zoneId) {
        return regleAccesRepository.findByZoneIdAndActiveTrue(zoneId).stream()
                .map(this::versDto)
                .toList();
    }

    @PostMapping
    public ResponseEntity<RegleAccesDto> creerRegle(@PathVariable Long zoneId, @RequestBody RegleAccesDto dto) {
        Zone zone = zoneRepository.findById(zoneId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Zone introuvable"));

        RegleAcces regle = new RegleAcces(
                zone,
                dto.typeVehiculeAutorise(),
                dto.heureDebut(),
                dto.heureFin(),
                dto.listeBlanche()
        );

        RegleAcces enregistree = regleAccesRepository.save(regle);
        return ResponseEntity.status(HttpStatus.CREATED).body(versDto(enregistree));
    }

    @DeleteMapping("/{regleId}")
    public ResponseEntity<Void> desactiverRegle(@PathVariable Long zoneId, @PathVariable Long regleId) {
        RegleAcces regle = regleAccesRepository.findById(regleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Règle introuvable"));

        regle.setActive(false); // Désactivation (s'applique immédiatement)
        regleAccesRepository.save(regle);
        return ResponseEntity.noContent().build();
    }

    private RegleAccesDto versDto(RegleAcces r) {
        return new RegleAccesDto(
                r.getId(),
                r.getZone().getId(),
                r.getTypeVehiculeAutorise(),
                r.getHeureDebut(),
                r.getHeureFin(),
                r.getListeBlanche(),
                r.isActive()
        );
    }
}