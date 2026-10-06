package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.service.AuthService;
import fr.kaplas.parkandsee.service.PaiementService;
import fr.kaplas.parkandsee.web.dto.ConnexionRequete;
import fr.kaplas.parkandsee.web.dto.InscriptionRequete;
import fr.kaplas.parkandsee.web.dto.MotDePasseRequete;
import fr.kaplas.parkandsee.web.dto.PaiementDto;
import fr.kaplas.parkandsee.web.dto.ProfilRequete;
import fr.kaplas.parkandsee.web.dto.SessionDto;
import fr.kaplas.parkandsee.web.dto.UtilisateurDto;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * US16 - Comptes et sessions. Le jeton de session reçu à la connexion se renvoie dans l'en-tête
 * "Authorization: Bearer <jeton>" pour les routes /api/auth/moi et /api/auth/deconnexion.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final PaiementService paiementService;

    public AuthController(AuthService authService, PaiementService paiementService) {
        this.authService = authService;
        this.paiementService = paiementService;
    }

    /** POST /api/auth/inscription : 201 avec la session ouverte ; 409 si l'e-mail existe déjà ; 400 si invalide. */
    @PostMapping("/inscription")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionDto inscription(@RequestBody InscriptionRequete requete) {
        return authService.inscrire(requete);
    }

    /** POST /api/auth/connexion : 200 avec le jeton ; 401 si l'e-mail ou le mot de passe est incorrect. */
    @PostMapping("/connexion")
    public SessionDto connexion(@RequestBody ConnexionRequete requete) {
        return authService.connecter(requete);
    }

    /** POST /api/auth/deconnexion : le jeton ne donne plus accès à rien. */
    @PostMapping("/deconnexion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deconnexion(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        authService.deconnecter(authorization);
    }

    /** GET /api/auth/moi : le compte de la session ; 401 sans jeton valide. */
    @GetMapping("/moi")
    public UtilisateurDto moi(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return authService.profil(authorization);
    }

    /** PATCH /api/auth/moi : modifie le prénom, le nom et l'e-mail ; 409 si l'e-mail appartient à un autre compte. */
    @PatchMapping("/moi")
    public UtilisateurDto modifierProfil(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody ProfilRequete requete) {
        return authService.modifierProfil(authorization, requete);
    }

    /** PATCH /api/auth/moi/mot-de-passe : exige l'ancien mot de passe ; 400 s'il est incorrect. */
    @PatchMapping("/moi/mot-de-passe")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changerMotDePasse(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody MotDePasseRequete requete) {
        authService.changerMotDePasse(authorization, requete);
    }

    /** GET /api/auth/moi/paiements : les paiements rattachés au compte, du plus récent au plus ancien. */
    @GetMapping("/moi/paiements")
    public List<PaiementDto> mesPaiements(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return paiementService.paiementsDe(authService.idUtilisateurConnecte(authorization));
    }
}
