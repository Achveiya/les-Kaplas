package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.ControleException;
import fr.kaplas.parkandsee.service.InfractionService;
import fr.kaplas.parkandsee.service.TransmissionService;
import fr.kaplas.parkandsee.service.VerbalisationService;
import fr.kaplas.parkandsee.web.dto.BaremeDto;
import fr.kaplas.parkandsee.web.dto.ErreurControleDto;
import fr.kaplas.parkandsee.web.dto.InfractionDto;
import fr.kaplas.parkandsee.web.dto.InfractionsZoneDto;
import fr.kaplas.parkandsee.web.dto.PageInfractionsDto;
import fr.kaplas.parkandsee.web.dto.VerbalisationRequete;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;
import org.springframework.http.CacheControl;
import fr.kaplas.parkandsee.domain.PhotoInfraction;
import fr.kaplas.parkandsee.service.PhotoInfractionService;
import java.io.IOException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * US13 - Verbalisation d'un véhicule, et US14 - historique des infractions. Toutes les routes exigent la session
 * d'un agent ou d'un gestionnaire : 401 sans session, 403 pour un compte conducteur.
 */
@RestController
@RequestMapping("/api/infractions")
public class InfractionController {

    private final InfractionService infractionService;
    private final VerbalisationService verbalisationService;
    private final TransmissionService transmissionService;
    private final AuthService authService;
    private final PhotoInfractionService photoService;

    public InfractionController(InfractionService infractionService, VerbalisationService verbalisationService,
                                TransmissionService transmissionService, AuthService authService,
                                PhotoInfractionService photoService) {
        this.photoService = photoService;
        this.infractionService = infractionService;
        this.verbalisationService = verbalisationService;
        this.transmissionService = transmissionService;
        this.authService = authService;
    }

    /**
     * POST /api/infractions : l'agent connecté verbalise un véhicule. L'infraction est enregistrée (201), puis
     * envoyée à l'API de verbalisation à distance : {@code statutTransmission} dit si elle a été acceptée
     * (TRANSMISE, avec le numéro d'avis), refusée (REJETEE) ou si l'envoi sera retenté (EN_ATTENTE).
     * 400 requête invalide ; 404 zone ou place inconnue ; 409 véhicule en règle, motif incohérent ou déjà verbalisé.
     */
    @PostMapping
    public ResponseEntity<InfractionDto> verbaliser(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody VerbalisationRequete requete) {
        Long agentId = authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        // Deux transactions : l'infraction est enregistrée même si l'API distante est lente ou en panne.
        Long infractionId = verbalisationService.enregistrer(requete, agentId);
        return ResponseEntity.status(HttpStatus.CREATED).body(transmissionService.transmettre(infractionId));
    }

    /**
     * PUT /api/infractions/{id}/photo (corps : l'image, multipart champ « photo ») : joint la photo de preuve prise par
     * l'agent ; une nouvelle photo remplace l'ancienne. 204 ; 400 vide ; 413 plus de 5 Mo ; 415 pas JPEG/PNG/WebP.
     */
    @PutMapping(value = "/{infractionId:\\d+}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> joindrePhoto(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long infractionId, @RequestParam("photo") MultipartFile photo) throws IOException {
        authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        photoService.joindre(infractionId, photo.getBytes());
        return ResponseEntity.noContent().build();
    }

    /** GET /api/infractions/{id}/photo : la photo de preuve ; 404 s'il n'y en a pas. */
    @GetMapping("/{infractionId:\\d+}/photo")
    public ResponseEntity<byte[]> photo(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long infractionId) {
        authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        PhotoInfraction photo = photoService.lire(infractionId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(photo.getTypeContenu()))
                .cacheControl(CacheControl.noStore()).body(photo.getContenu());
    }

    /** GET /api/infractions/{id} : une infraction et l'état de sa transmission. */
    @GetMapping("/{infractionId:\\d+}")
    public InfractionDto infraction(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long infractionId) {
        authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        return transmissionService.trouver(infractionId);
    }

    /**
     * POST /api/infractions/{id}/transmission : renvoie tout de suite à l'API distante une infraction en attente ou
     * en échec. 409 si elle est déjà transmise ou refusée.
     */
    @PostMapping("/{infractionId:\\d+}/transmission")
    public InfractionDto retransmettre(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long infractionId) {
        authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        return transmissionService.retransmettre(infractionId);
    }

    /** GET /api/infractions/bareme : le montant de l'amende pour chaque motif. */
    @GetMapping("/bareme")
    public List<BaremeDto> bareme(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        return verbalisationService.bareme();
    }

    /**
     * GET /api/infractions?zoneId=&parkingId=&motif=&du=&au=&plaque=&page=&taille= : les infractions, de la plus
     * récente à la plus ancienne, par pages (page à partir de 0, 20 par défaut, 100 au plus). Tous les filtres sont
     * facultatifs ; du et au sont des jours AAAA-MM-JJ inclus.
     */
    @GetMapping
    public PageInfractionsDto historique(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam(required = false) Long zoneId,
            @RequestParam(required = false) Long parkingId,
            @RequestParam(required = false) String motif,
            @RequestParam(required = false) String du,
            @RequestParam(required = false) String au,
            @RequestParam(required = false) String plaque,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer taille) {
        authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        return infractionService.historique(zoneId, parkingId, motif, du, au, plaque, page, taille);
    }

    /**
     * GET /api/infractions/par-zone?parkingId=&du=&au= : le nombre d'infractions de chaque zone sur la période,
     * détaillé par motif, zones sans infraction comprises.
     */
    @GetMapping("/par-zone")
    public List<InfractionsZoneDto> parZone(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam(required = false) Long parkingId,
            @RequestParam(required = false) String du,
            @RequestParam(required = false) String au) {
        authService.exigerRole(authorization, Role.AGENT, Role.GESTIONNAIRE);
        return infractionService.parZone(parkingId, du, au);
    }

    @ExceptionHandler(ControleException.class)
    public ResponseEntity<ErreurControleDto> erreur(ControleException exception) {
        return ResponseEntity.status(exception.getStatut())
                .body(new ErreurControleDto(exception.getCode(), exception.getMessage()));
    }
}
