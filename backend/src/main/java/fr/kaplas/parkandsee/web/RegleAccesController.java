/**
 * Controller REST : Gestion des règles d'accès par zone
 * User Story : US14 – Règles de contrôle d'accès par zone (SCRUM-72)
 *
 * Expose les endpoints d'API REST pour l'administration des règles d'accès par zone, réservés aux gestionnaires
 * (401 sans session, 403 pour un autre rôle) :
 * - GET    /api/zones/{zoneId}/regles : Lister les règles actives d'une zone.
 * - POST   /api/zones/{zoneId}/regles : Créer une nouvelle règle de restriction d'accès (400 si elle est vide).
 * - DELETE /api/zones/{zoneId}/regles/{regleId} : Désactiver une règle existante de cette zone.
 * - GET    /api/zones/{zoneId}/regles/historique : Historique des modifications (SCRUM-73).
 */
package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.RegleAcces;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.RegleAccesRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.web.dto.RegleAccesDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import fr.kaplas.parkandsee.domain.HistoriqueRegleAcces;
import fr.kaplas.parkandsee.repository.HistoriqueRegleAccesRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.web.dto.HistoriqueRegleDto;

@RestController
@RequestMapping("/api/zones/{zoneId}/regles")
public class RegleAccesController {

    private final RegleAccesRepository regleAccesRepository;
    private final ZoneRepository zoneRepository;
    private final AuthService authService;
    private final HistoriqueRegleAccesRepository historiqueRepository;
    private final UtilisateurRepository utilisateurRepository;

    public RegleAccesController(RegleAccesRepository regleAccesRepository, ZoneRepository zoneRepository,
                                AuthService authService, HistoriqueRegleAccesRepository historiqueRepository,
                                UtilisateurRepository utilisateurRepository) {
        this.historiqueRepository = historiqueRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.regleAccesRepository = regleAccesRepository;
        this.zoneRepository = zoneRepository;
        this.authService = authService;
    }

    @GetMapping
    public List<RegleAccesDto> listerRegles(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long zoneId) {
        authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return regleAccesRepository.findByZoneIdAndActiveTrue(zoneId).stream()
                .map(this::versDto)
                .toList();
    }

    @PostMapping
    public ResponseEntity<RegleAccesDto> creerRegle(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long zoneId, @RequestBody RegleAccesDto dto) {
        Long auteurId = authService.exigerRole(authorization, Role.GESTIONNAIRE);
        Zone zone = zoneRepository.findById(zoneId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Zone introuvable"));

        boolean vide = dto.typeVehiculeAutorise() == null && dto.heureDebut() == null && dto.heureFin() == null
                && (dto.listeBlanche() == null || dto.listeBlanche().isEmpty());
        if (vide) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Indiquez au moins un type de véhicule, une plage horaire ou une liste blanche.");
        }

        RegleAcces regle = new RegleAcces(
                zone,
                dto.typeVehiculeAutorise(),
                dto.heureDebut(),
                dto.heureFin(),
                dto.listeBlanche() == null ? null : new java.util.ArrayList<>(dto.listeBlanche())
        );

        RegleAcces enregistree = regleAccesRepository.save(regle);
        tracer(enregistree, "CREATION", "Ajout : " + decrire(enregistree), auteurId);
        return ResponseEntity.status(HttpStatus.CREATED).body(versDto(enregistree));
    }

    @DeleteMapping("/{regleId}")
    public ResponseEntity<Void> desactiverRegle(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long zoneId, @PathVariable Long regleId) {
        Long auteurId = authService.exigerRole(authorization, Role.GESTIONNAIRE);
        RegleAcces regle = regleAccesRepository.findById(regleId)
                .filter(r -> r.getZone().getId().equals(zoneId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Règle introuvable"));

        regle.setActive(false); // Désactivation (s'applique immédiatement)
        regleAccesRepository.save(regle);
        tracer(regle, "DESACTIVATION", "Désactivation : " + decrire(regle), auteurId);
        return ResponseEntity.noContent().build();
    }

    /**
     * SCRUM-73 - GET /api/zones/{zoneId}/regles/historique : les modifications des règles de la zone, de la plus
     * récente à la plus ancienne (date du serveur, auteur, action). Réservé aux gestionnaires.
     */
    @GetMapping("/historique")
    public List<HistoriqueRegleDto> historique(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long zoneId) {
        authService.exigerRole(authorization, Role.GESTIONNAIRE);
        return historiqueRepository.findByZoneIdOrderByFaitLeDescIdDesc(zoneId).stream()
                .map(h -> new HistoriqueRegleDto(h.getId(), h.getRegleId(), h.getAction(), h.getDescription(),
                        h.getAuteur().getPrenom() + " " + h.getAuteur().getNom().charAt(0) + ".", h.getFaitLe()))
                .toList();
    }

    private void tracer(RegleAcces regle, String action, String description, Long auteurId) {
        historiqueRepository.save(new HistoriqueRegleAcces(regle.getZone(), regle.getId(), action, description,
                utilisateurRepository.getReferenceById(auteurId), LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)));
    }

    /** « MOTO · 08:00–20:00 · liste blanche (2) » */
    private static String decrire(RegleAcces r) {
        List<String> parties = new java.util.ArrayList<>();
        if (r.getTypeVehiculeAutorise() != null) parties.add("réservé " + r.getTypeVehiculeAutorise());
        if (r.getHeureDebut() != null || r.getHeureFin() != null) {
            parties.add((r.getHeureDebut() == null ? "…" : r.getHeureDebut()) + "–" + (r.getHeureFin() == null ? "…" : r.getHeureFin()));
        }
        if (r.getListeBlanche() != null && !r.getListeBlanche().isEmpty()) parties.add("liste blanche (" + r.getListeBlanche().size() + ")");
        return "règle " + r.getId() + " · " + String.join(" · ", parties);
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
