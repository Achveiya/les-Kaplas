package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.CalendrierException;
import fr.kaplas.parkandsee.service.CalendrierService;
import fr.kaplas.parkandsee.web.dto.CalendrierDto;
import fr.kaplas.parkandsee.web.dto.ConnexionCalendrierRequete;
import fr.kaplas.parkandsee.web.dto.ErreurCalendrierDto;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * SCRUM-34 - Synchroniser ses réservations avec son calendrier professionnel.
 *
 * - GET    /api/calendrier : état de la connexion du compte (401 sans session) ;
 * - POST   /api/calendrier { fournisseur } : connecte le calendrier et renvoie, une seule fois, l'adresse
 *          d'abonnement (201) ; une reconnexion remplace l'adresse ;
 * - DELETE /api/calendrier : déconnecte le calendrier (204) ;
 * - GET    /api/calendrier/flux/{jeton}.ics : le flux iCalendar lu par le calendrier. Sans en-tête Authorization
 *          (un calendrier ne sait pas en envoyer) : c'est le jeton secret de l'adresse qui protège le flux ; 404 s'il
 *          est inconnu ;
 * - GET    /api/calendrier/reservations/{id}.ics : une réservation du compte en fichier à ouvrir (404 sinon).
 */
@RestController
@RequestMapping("/api/calendrier")
public class CalendrierController {

    private static final MediaType TEXT_CALENDAR = new MediaType("text", "calendar", StandardCharsets.UTF_8);

    private final CalendrierService calendrierService;
    private final AuthService authService;

    public CalendrierController(CalendrierService calendrierService, AuthService authService) {
        this.calendrierService = calendrierService;
        this.authService = authService;
    }

    @GetMapping
    public CalendrierDto etat(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return calendrierService.etat(authService.idUtilisateurConnecte(authorization));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CalendrierDto connecter(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody(required = false) ConnexionCalendrierRequete requete) {
        Long utilisateurId = authService.idUtilisateurConnecte(authorization);
        return calendrierService.connecter(utilisateurId, requete == null ? null : requete.fournisseur());
    }

    @DeleteMapping
    public ResponseEntity<Void> deconnecter(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        calendrierService.deconnecter(authService.idUtilisateurConnecte(authorization));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/flux/{jeton}.ics")
    public ResponseEntity<String> flux(@PathVariable String jeton) {
        try {
            return ResponseEntity.ok()
                    .contentType(TEXT_CALENDAR)
                    .cacheControl(CacheControl.noCache())
                    .body(calendrierService.flux(jeton));
        } catch (CalendrierException exception) {
            // Réponse en texte : un calendrier qui demande text/calendar refuserait du JSON.
            return ResponseEntity.status(exception.getStatut())
                    .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                    .body(exception.getMessage());
        }
    }

    @GetMapping("/reservations/{reservationId}.ics")
    public ResponseEntity<String> fichierReservation(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long reservationId) {
        String ics = calendrierService.fichierReservation(authService.idUtilisateurConnecte(authorization), reservationId);
        return ResponseEntity.ok()
                .contentType(TEXT_CALENDAR)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("reservation-" + reservationId + ".ics").build().toString())
                .body(ics);
    }

    @ExceptionHandler(CalendrierException.class)
    public ResponseEntity<ErreurCalendrierDto> erreur(CalendrierException exception) {
        return ResponseEntity.status(exception.getStatut())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ErreurCalendrierDto(exception.getCode(), exception.getMessage()));
    }
}
