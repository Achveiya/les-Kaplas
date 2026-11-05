package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.web.dto.SessionDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * US15 - Connexion par le compte professionnel de l'organisation (SSO OpenID Connect, flux "authorization code" avec
 * PKCE). L'utilisateur n'a pas de compte à créer : à sa première connexion, son compte Park &amp; See est relié à son
 * compte professionnel (même e-mail vérifié) ou créé à partir de l'ID token.
 *
 * <ol>
 *   <li>{@link #demarrer()} : le navigateur part vers le fournisseur avec un {@code state}, un {@code nonce} et un défi
 *       PKCE ; le serveur garde la demande 10 minutes.</li>
 *   <li>{@link #terminer} : au retour, le code est échangé contre l'ID token, validé, puis le compte est reconnu. Le
 *       navigateur reçoit un code d'échange à usage unique, valable 1 minute (pas le jeton de session dans l'adresse).</li>
 *   <li>{@link #echanger} : l'application web échange ce code contre une session ordinaire (jeton Bearer, US16).</li>
 * </ol>
 *
 * Les demandes et codes d'échange sont gardés en mémoire : ils ne valent que pour l'instance qui les a créés, ce qui
 * convient à un serveur unique (une base partagée serait nécessaire pour plusieurs instances).
 */
@Service
public class SsoService {

    /** Marque d'un compte créé par SSO, sans mot de passe : la connexion par mot de passe lui est fermée. */
    public static final String SANS_MOT_DE_PASSE = "!sso-sans-mot-de-passe";

    public static final Duration DUREE_DEMANDE = Duration.ofMinutes(10);
    static final Duration DUREE_CODE_ECHANGE = Duration.ofMinutes(1);
    /** Au-delà, les nouvelles demandes sont refusées : la mémoire du serveur ne peut pas être remplie de demandes. */
    static final int DEMANDES_MAX = 10_000;

    private static final Logger log = LoggerFactory.getLogger(SsoService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int LONGUEUR_NOM_MAX = 100;

    /** Demande en cours, rangée par {@code state}. */
    private record Demande(String nonce, String verificateur, Instant expireA) {
    }

    /** Code d'échange remis au navigateur, rangé par sa valeur. */
    private record Echange(Long utilisateurId, Instant expireA) {
    }

    /** Le départ vers le fournisseur : l'adresse où envoyer le navigateur, et le {@code state} à lier au navigateur. */
    public record Demarrage(URI redirection, String etat) {
    }

    private final ProprietesSso proprietes;
    private final FournisseurIdentite fournisseur;
    private final UtilisateurRepository utilisateurRepository;
    private final AuthService authService;
    private final SecureRandom aleatoire = new SecureRandom();
    private final Map<String, Demande> demandes = new ConcurrentHashMap<>();
    private final Map<String, Echange> echanges = new ConcurrentHashMap<>();
    private Clock horloge = Clock.systemUTC();

    public SsoService(ProprietesSso proprietes, FournisseurIdentite fournisseur,
                      UtilisateurRepository utilisateurRepository, AuthService authService) {
        this.proprietes = proprietes;
        this.fournisseur = fournisseur;
        this.utilisateurRepository = utilisateurRepository;
        this.authService = authService;
    }

    /** Le SSO est-il proposé (activé et configuré) ? */
    public boolean estUtilisable() {
        return proprietes.estUtilisable();
    }

    public String libelle() {
        return proprietes.libelle();
    }

    /** L'adresse de l'application web, où le navigateur revient après le SSO. */
    public String urlFrontend() {
        return proprietes.frontend();
    }

    /** Prépare la demande et renvoie l'adresse du fournisseur d'identité. */
    public Demarrage demarrer() {
        exigerUtilisable();
        Instant maintenant = horloge.instant();
        purger(maintenant);
        if (demandes.size() >= DEMANDES_MAX) {
            throw new SsoException("TROP_DE_DEMANDES", "Trop de connexions SSO en cours");
        }
        String etat = aleatoire(32);
        String nonce = aleatoire(32);
        String verificateur = aleatoire(48);
        URI adresse = fournisseur.adresseAutorisation(etat, nonce, defiPkce(verificateur));
        demandes.put(etat, new Demande(nonce, verificateur, maintenant.plus(DUREE_DEMANDE)));
        return new Demarrage(adresse, etat);
    }

    /**
     * Le retour du fournisseur : vérifie que la demande vient bien de ce navigateur ({@code state} égal au cookie),
     * échange le code, valide l'ID token et reconnaît (ou crée) le compte.
     *
     * @param erreur paramètre {@code error} du retour, si le fournisseur a refusé ou si l'utilisateur a annulé
     * @return le code d'échange à usage unique à remettre à l'application web
     */
    @Transactional
    public String terminer(String code, String etat, String etatNavigateur, String erreur) {
        exigerUtilisable();
        Demande demande = etat == null ? null : demandes.remove(etat);
        if (erreur != null && !erreur.isBlank()) {
            throw new SsoException("REFUS_FOURNISSEUR", "Le fournisseur d'identité a renvoyé l'erreur " + erreur);
        }
        Instant maintenant = horloge.instant();
        if (demande == null || etatNavigateur == null || !MessageDigest.isEqual(
                etat.getBytes(StandardCharsets.UTF_8), etatNavigateur.getBytes(StandardCharsets.UTF_8))) {
            throw new SsoException("DEMANDE_INVALIDE", "Retour SSO sans demande correspondante dans ce navigateur");
        }
        if (!demande.expireA().isAfter(maintenant)) {
            throw new SsoException("DEMANDE_EXPIREE", "Retour SSO après l'expiration de la demande");
        }
        if (code == null || code.isBlank()) {
            throw new SsoException("DEMANDE_INVALIDE", "Retour SSO sans code d'autorisation");
        }

        Jwt idToken = fournisseur.echangerCode(code, demande.verificateur(), demande.nonce());
        Utilisateur utilisateur = compteDe(idToken);

        purger(maintenant);
        String codeEchange = aleatoire(32);
        echanges.put(codeEchange, new Echange(utilisateur.getId(), maintenant.plus(DUREE_CODE_ECHANGE)));
        log.info("Connexion SSO du compte {}", utilisateur.getId());
        return codeEchange;
    }

    /** Échange le code remis au navigateur contre une session ; il ne sert qu'une fois. 401 s'il est inconnu ou expiré. */
    @Transactional
    public SessionDto echanger(String codeEchange) {
        Echange echange = codeEchange == null ? null : echanges.remove(codeEchange);
        if (echange == null || !echange.expireA().isAfter(horloge.instant())) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "CODE_SSO_INVALIDE",
                    "La connexion par compte professionnel a expiré : recommencez.");
        }
        Utilisateur utilisateur = utilisateurRepository.findById(echange.utilisateurId())
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "CODE_SSO_INVALIDE",
                        "La connexion par compte professionnel a expiré : recommencez."));
        return authService.ouvrirSession(utilisateur);
    }

    /**
     * Le compte Park &amp; See de ce compte professionnel : celui qui lui est déjà relié ({@code sub}), sinon celui qui a
     * le même e-mail (vérifié par le fournisseur), qui lui est alors relié, sinon un nouveau compte.
     */
    Utilisateur compteDe(Jwt idToken) {
        String sujet = idToken.getSubject();
        Utilisateur relie = utilisateurRepository.findBySsoSujet(sujet).orElse(null);
        if (relie != null) return relie;

        String email = idToken.getClaimAsString("email");
        email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw new SsoException("EMAIL_ABSENT", "L'ID token ne contient pas d'e-mail valide");
        }
        if (proprietes.emailVerifieRequis() && !Boolean.TRUE.equals(emailVerifie(idToken))) {
            throw new SsoException("EMAIL_NON_VERIFIE", "L'e-mail du compte professionnel n'est pas vérifié");
        }

        Utilisateur existant = utilisateurRepository.findByEmailIgnoreCase(email).orElse(null);
        if (existant != null) {
            if (existant.getSsoSujet() != null) {
                // Ce compte est déjà relié à un autre compte professionnel.
                throw new SsoException("COMPTE_DEJA_LIE", "Le compte de cet e-mail est relié à un autre compte SSO");
            }
            existant.setSsoSujet(sujet);
            return existant;
        }

        Utilisateur nouveau = new Utilisateur(nom(idToken, email), prenom(idToken, email), email, SANS_MOT_DE_PASSE,
                role(idToken));
        nouveau.setSsoSujet(sujet);
        return utilisateurRepository.save(nouveau);
    }

    /**
     * Le rôle d'un nouveau compte, lu dans le claim configuré ({@code SSO_CLAIM_ROLES}, chemin pointé accepté, ex.
     * "realm_access.roles") ; conducteur par défaut. Le rôle d'un compte existant n'est pas modifié.
     */
    Role role(Jwt idToken) {
        String claim = proprietes.claimRoles();
        if (claim == null || claim.isBlank()) return Role.CONDUCTEUR;
        Object valeur = idToken.getClaims();
        for (String partie : claim.trim().split("\\.")) {
            valeur = valeur instanceof Map<?, ?> objet ? objet.get(partie) : null;
        }
        List<String> valeurs = new ArrayList<>();
        if (valeur instanceof Collection<?> liste) liste.forEach(element -> valeurs.add(String.valueOf(element)));
        else if (valeur instanceof String texte) valeurs.addAll(List.of(texte.split("[\\s,]+")));
        if (correspond(valeurs, proprietes.valeurGestionnaire())) return Role.GESTIONNAIRE;
        if (correspond(valeurs, proprietes.valeurAgent())) return Role.AGENT;
        return Role.CONDUCTEUR;
    }

    private static boolean correspond(List<String> valeurs, String attendue) {
        return attendue != null && !attendue.isBlank() && valeurs.contains(attendue.trim());
    }

    private static Boolean emailVerifie(Jwt idToken) {
        Object valeur = idToken.getClaims().get("email_verified");
        if (valeur instanceof Boolean booleen) return booleen;
        return valeur instanceof String texte ? Boolean.valueOf(texte.trim()) : null;
    }

    private static String prenom(Jwt idToken, String email) {
        String prenom = idToken.getClaimAsString("given_name");
        if (renseigne(prenom)) return tronquer(prenom);
        String nomComplet = idToken.getClaimAsString("name");
        if (renseigne(nomComplet) && nomComplet.trim().contains(" ")) {
            return tronquer(nomComplet.trim().substring(0, nomComplet.trim().lastIndexOf(' ')));
        }
        return tronquer(email.substring(0, email.indexOf('@')));
    }

    private static String nom(Jwt idToken, String email) {
        String nom = idToken.getClaimAsString("family_name");
        if (renseigne(nom)) return tronquer(nom);
        String nomComplet = idToken.getClaimAsString("name");
        if (renseigne(nomComplet)) {
            String texte = nomComplet.trim();
            return tronquer(texte.substring(texte.lastIndexOf(' ') + 1));
        }
        return tronquer(email.substring(0, email.indexOf('@')));
    }

    private static boolean renseigne(String valeur) {
        return valeur != null && !valeur.isBlank();
    }

    private static String tronquer(String valeur) {
        String texte = valeur.trim();
        return texte.length() > LONGUEUR_NOM_MAX ? texte.substring(0, LONGUEUR_NOM_MAX) : texte;
    }

    private void exigerUtilisable() {
        if (!proprietes.estUtilisable()) {
            throw new SsoException("SSO_INACTIF", "La connexion SSO n'est pas configurée");
        }
    }

    private void purger(Instant maintenant) {
        demandes.values().removeIf(demande -> !demande.expireA().isAfter(maintenant));
        echanges.values().removeIf(echange -> !echange.expireA().isAfter(maintenant));
    }

    private String aleatoire(int octets) {
        byte[] valeur = new byte[octets];
        aleatoire.nextBytes(valeur);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(valeur);
    }

    /** PKCE (RFC 7636), méthode S256 : BASE64URL(SHA-256(vérificateur)). */
    static String defiPkce(String verificateur) {
        try {
            byte[] empreinte = MessageDigest.getInstance("SHA-256").digest(verificateur.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(empreinte);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Pour les tests : l'heure du serveur. */
    void utiliserHorloge(Clock horloge) {
        this.horloge = horloge;
    }
}
