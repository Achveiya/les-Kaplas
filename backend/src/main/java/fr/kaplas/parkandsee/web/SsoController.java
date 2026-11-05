package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.service.SsoException;
import fr.kaplas.parkandsee.service.SsoService;
import fr.kaplas.parkandsee.web.dto.ConfigurationSsoDto;
import fr.kaplas.parkandsee.web.dto.EchangeSsoRequete;
import fr.kaplas.parkandsee.web.dto.SessionDto;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Duration;

/**
 * US15 - Connexion par le compte professionnel (SSO OpenID Connect). Parcours du navigateur :
 * <ol>
 *   <li>GET /api/auth/sso/autorisation : redirection vers le fournisseur d'identité ; un cookie lie la demande à ce
 *       navigateur.</li>
 *   <li>Le fournisseur renvoie vers GET /api/auth/sso/retour, qui redirige vers l'application web :
 *       {@code /connexion/sso?code=…} en cas de succès, {@code /connexion?sso=echec&raison=…} sinon. L'écran de
 *       connexion propose alors la connexion classique.</li>
 *   <li>POST /api/auth/sso/echange : l'application web échange le code contre une session (comme
 *       POST /api/auth/connexion).</li>
 * </ol>
 * GET /api/auth/sso/config dit à l'écran de connexion s'il doit proposer le SSO.
 */
@RestController
@RequestMapping("/api/auth/sso")
public class SsoController {

    static final String COOKIE_ETAT = "parkandsee_sso";
    private static final String CHEMIN_COOKIE = "/api/auth/sso";

    private static final Logger log = LoggerFactory.getLogger(SsoController.class);

    private final SsoService ssoService;

    public SsoController(SsoService ssoService) {
        this.ssoService = ssoService;
    }

    /** GET /api/auth/sso/config : le SSO est-il proposé, et sous quel nom ? */
    @GetMapping("/config")
    public ConfigurationSsoDto configuration() {
        return new ConfigurationSsoDto(ssoService.estUtilisable(), ssoService.estUtilisable() ? ssoService.libelle() : null);
    }

    /** GET /api/auth/sso/autorisation : 302 vers le fournisseur d'identité (ou vers l'écran de connexion si échec). */
    @GetMapping("/autorisation")
    public ResponseEntity<Void> autorisation(HttpServletRequest requete) {
        try {
            SsoService.Demarrage demarrage = ssoService.demarrer();
            // Le cookie vit aussi longtemps que la demande gardée par le serveur.
            return redirection(demarrage.redirection(), cookie(demarrage.etat(), SsoService.DUREE_DEMANDE, requete));
        } catch (SsoException echec) {
            return echec(echec, requete);
        }
    }

    /** GET /api/auth/sso/retour : adresse de retour déclarée chez le fournisseur d'identité. */
    @GetMapping("/retour")
    public ResponseEntity<Void> retour(@RequestParam(required = false) String code,
                                       @RequestParam(required = false) String state,
                                       @RequestParam(required = false) String error,
                                       @CookieValue(name = COOKIE_ETAT, required = false) String etatNavigateur,
                                       HttpServletRequest requete) {
        try {
            String codeEchange = ssoService.terminer(code, state, etatNavigateur, error);
            URI application = UriComponentsBuilder.fromUriString(ssoService.urlFrontend() + "/connexion/sso")
                    .queryParam("code", codeEchange).build().toUri();
            return redirection(application, cookie("", Duration.ZERO, requete));
        } catch (SsoException echec) {
            return echec(echec, requete);
        }
    }

    /** POST /api/auth/sso/echange : 200 avec la session ; 401 si le code est inconnu, déjà utilisé ou expiré. */
    @PostMapping("/echange")
    public SessionDto echange(@RequestBody EchangeSsoRequete requete) {
        return ssoService.echanger(requete.code());
    }

    /** Retour à l'écran de connexion avec la raison de l'échec : la connexion classique y reste proposée. */
    private ResponseEntity<Void> echec(SsoException echec, HttpServletRequest requete) {
        log.warn("Connexion SSO impossible ({}) : {}", echec.getCode(), echec.getMessage());
        URI connexion = UriComponentsBuilder.fromUriString(ssoService.urlFrontend() + "/connexion")
                .queryParam("sso", "echec").queryParam("raison", echec.getCode()).build().toUri();
        return redirection(connexion, cookie("", Duration.ZERO, requete));
    }

    private static ResponseEntity<Void> redirection(URI adresse, ResponseCookie cookie) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(adresse)
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .build();
    }

    /**
     * Le cookie qui lie la demande au navigateur : HttpOnly (illisible par JavaScript), SameSite=Lax (envoyé lors du
     * retour depuis le fournisseur, qui est une navigation), limité aux routes du SSO. Une durée nulle l'efface.
     */
    private static ResponseCookie cookie(String valeur, Duration duree, HttpServletRequest requete) {
        return ResponseCookie.from(COOKIE_ETAT, valeur)
                .httpOnly(true)
                .secure(requete.isSecure())
                .sameSite("Lax")
                .path(CHEMIN_COOKIE)
                .maxAge(duree)
                .build();
    }
}
