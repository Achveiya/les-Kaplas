package fr.kaplas.parkandsee.service;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * US15 - Dialogue avec le fournisseur d'identité OpenID Connect de l'organisation : lecture de sa configuration
 * (découverte), adresse d'autorisation, échange du code contre les jetons et validation de l'ID token.
 *
 * La configuration du fournisseur n'est pas lue au démarrage : le serveur démarre même si le fournisseur est
 * injoignable, et la connexion classique reste disponible. Elle est relue à chaque départ vers le fournisseur, ce qui
 * vérifie qu'il répond avant d'y envoyer l'utilisateur. Chaque appel est limité à {@link ProprietesSso#delaiReseau()}.
 */
@Component
public class FournisseurIdentite {

    /** Configuration publiée par le fournisseur à {@code <issuer>/.well-known/openid-configuration}. */
    record Metadonnees(String emetteur, String autorisation, String jetons, String cles) {
    }

    private final ProprietesSso proprietes;
    private final RestTemplate http;
    private volatile Metadonnees metadonnees;
    private volatile NimbusJwtDecoder decodeur;

    public FournisseurIdentite(ProprietesSso proprietes) {
        this.proprietes = proprietes;
        SimpleClientHttpRequestFactory fabrique = new SimpleClientHttpRequestFactory();
        fabrique.setConnectTimeout(proprietes.delaiReseau());
        fabrique.setReadTimeout(proprietes.delaiReseau());
        this.http = new RestTemplate(fabrique);
    }

    /**
     * L'adresse de la page de connexion du fournisseur, avec le flux "authorization code" et PKCE (S256).
     *
     * @param etat      valeur {@code state}, renvoyée telle quelle au retour (protection contre la falsification)
     * @param nonce     valeur {@code nonce}, recopiée par le fournisseur dans l'ID token (protection contre le rejeu)
     * @param challenge empreinte PKCE du vérificateur gardé par le serveur
     */
    public URI adresseAutorisation(String etat, String nonce, String challenge) {
        Map<String, String> valeurs = new LinkedHashMap<>();
        valeurs.put("response_type", "code");
        valeurs.put("client_id", proprietes.clientId());
        valeurs.put("redirect_uri", proprietes.redirectUri());
        valeurs.put("scope", scopes());
        valeurs.put("state", etat);
        valeurs.put("nonce", nonce);
        valeurs.put("code_challenge", challenge);
        valeurs.put("code_challenge_method", "S256");
        // Configuration relue : si le fournisseur ne répond pas, l'utilisateur reste dans l'application (connexion
        // classique) au lieu d'arriver sur une page d'erreur du navigateur.
        UriComponentsBuilder adresse = UriComponentsBuilder.fromUriString(actualiser().autorisation());
        valeurs.keySet().forEach(nom -> adresse.queryParam(nom, "{" + nom + "}"));
        return adresse.encode().buildAndExpand(valeurs).toUri();
    }

    /**
     * Échange le code reçu au retour contre les jetons, et renvoie l'ID token validé : signature (clés publiées par
     * le fournisseur), émetteur, audience (notre application), expiration et nonce.
     */
    public Jwt echangerCode(String code, String verificateur, String nonceAttendu) {
        Metadonnees fournisseur = metadonnees();
        MultiValueMap<String, String> formulaire = new LinkedMultiValueMap<>();
        formulaire.add("grant_type", "authorization_code");
        formulaire.add("code", code);
        formulaire.add("redirect_uri", proprietes.redirectUri());
        formulaire.add("client_id", proprietes.clientId());
        if (proprietes.clientSecret() != null && !proprietes.clientSecret().isBlank()) {
            formulaire.add("client_secret", proprietes.clientSecret());
        }
        formulaire.add("code_verifier", verificateur);
        HttpHeaders entetes = new HttpHeaders();
        entetes.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        entetes.setAccept(List.of(MediaType.APPLICATION_JSON));

        Map<?, ?> reponse;
        try {
            reponse = http.postForObject(fournisseur.jetons(), new HttpEntity<>(formulaire, entetes), Map.class);
        } catch (RestClientResponseException refus) {
            if (refus.getStatusCode().is5xxServerError()) {
                throw new SsoException("FOURNISSEUR_INJOIGNABLE",
                        "Fournisseur d'identité en erreur (HTTP " + refus.getStatusCode().value() + ")");
            }
            throw new SsoException("ECHANGE_REFUSE",
                    "Le fournisseur d'identité a refusé l'échange du code (HTTP " + refus.getStatusCode().value() + ")");
        } catch (RestClientException panne) {
            throw new SsoException("FOURNISSEUR_INJOIGNABLE", "Fournisseur d'identité injoignable (jetons)", panne);
        }
        Object idToken = reponse == null ? null : reponse.get("id_token");
        if (!(idToken instanceof String jeton) || jeton.isBlank()) {
            throw new SsoException("JETON_INVALIDE", "La réponse du fournisseur ne contient pas d'ID token");
        }
        return valider(jeton, nonceAttendu);
    }

    private Jwt valider(String jeton, String nonceAttendu) {
        Jwt idToken;
        try {
            idToken = decodeur().decode(jeton);
        } catch (BadJwtException invalide) {
            throw new SsoException("JETON_INVALIDE", "ID token refusé : " + invalide.getMessage());
        } catch (JwtException panne) {
            // Les clés de signature n'ont pas pu être lues chez le fournisseur.
            throw new SsoException("FOURNISSEUR_INJOIGNABLE", "Clés du fournisseur d'identité illisibles", panne);
        }
        if (idToken.getExpiresAt() == null || idToken.getSubject() == null || idToken.getSubject().isBlank()) {
            throw new SsoException("JETON_INVALIDE", "ID token sans expiration ou sans sujet");
        }
        if (nonceAttendu == null || !nonceAttendu.equals(idToken.getClaimAsString("nonce"))) {
            throw new SsoException("JETON_INVALIDE", "Le nonce de l'ID token ne correspond pas à la demande");
        }
        return idToken;
    }

    /** La configuration du fournisseur, lue au premier usage puis gardée ; un échec n'est pas gardé. */
    Metadonnees metadonnees() {
        Metadonnees connues = metadonnees;
        return connues != null ? connues : actualiser();
    }

    /**
     * Relit la configuration du fournisseur et la garde. Si ses adresses ont changé, le décodeur de l'ID token est
     * reconstruit ; sinon il est gardé, avec les clés publiques déjà lues.
     */
    Metadonnees actualiser() {
        Metadonnees lues = lire();
        if (!lues.equals(metadonnees)) {
            metadonnees = lues;
            decodeur = null;
        }
        return lues;
    }

    private Metadonnees lire() {
        String emetteur = proprietes.emetteur();
        Map<?, ?> document;
        try {
            document = http.getForObject(emetteur + "/.well-known/openid-configuration", Map.class);
        } catch (RestClientException panne) {
            throw new SsoException("FOURNISSEUR_INJOIGNABLE", "Fournisseur d'identité injoignable (découverte)", panne);
        }
        if (document == null) {
            throw new SsoException("FOURNISSEUR_INJOIGNABLE", "Configuration du fournisseur d'identité vide");
        }
        Metadonnees lues = new Metadonnees(texte(document, "issuer"), texte(document, "authorization_endpoint"),
                texte(document, "token_endpoint"), texte(document, "jwks_uri"));
        // OpenID Connect Discovery : l'émetteur publié doit être celui qui est configuré.
        if (!emetteur.equals(lues.emetteur().replaceAll("/+$", ""))) {
            throw new SsoException("CONFIGURATION_SSO_INVALIDE",
                    "L'émetteur publié (" + lues.emetteur() + ") n'est pas celui configuré (" + emetteur + ")");
        }
        return lues;
    }

    private NimbusJwtDecoder decodeur() {
        NimbusJwtDecoder connu = decodeur;
        if (connu != null) return connu;
        Metadonnees fournisseur = metadonnees();
        NimbusJwtDecoder nouveau = NimbusJwtDecoder.withJwkSetUri(fournisseur.cles()).restOperations(http).build();
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<Collection<String>>(JwtClaimNames.AUD,
                aud -> aud != null && aud.contains(proprietes.clientId()));
        nouveau.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(fournisseur.emetteur()), audience));
        decodeur = nouveau;
        return nouveau;
    }

    private String scopes() {
        String demandes = proprietes.scopes() == null ? "" : proprietes.scopes().trim();
        return (" " + demandes + " ").contains(" openid ") ? demandes : ("openid " + demandes).trim();
    }

    private static String texte(Map<?, ?> document, String champ) {
        Object valeur = document.get(champ);
        if (!(valeur instanceof String texte) || texte.isBlank()) {
            throw new SsoException("CONFIGURATION_SSO_INVALIDE", "Configuration du fournisseur sans « " + champ + " »");
        }
        return texte;
    }
}
