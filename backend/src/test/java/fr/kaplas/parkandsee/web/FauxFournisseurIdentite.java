package fr.kaplas.parkandsee.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * US15 - Faux fournisseur d'identité OpenID Connect pour les tests (SCRUM-74, SCRUM-76) : un vrai serveur HTTP local
 * (JDK), qui publie sa configuration ({@code /.well-known/openid-configuration}), ses clés publiques ({@code /jwks}) et
 * échange les codes d'autorisation contre des ID tokens signés en RS256 ({@code /token}).
 *
 * La page de connexion du fournisseur n'est pas simulée : le test joue l'utilisateur qui s'y connecte en appelant
 * {@link #autoriser}, qui renvoie le code que le fournisseur aurait mis dans l'adresse de retour.
 */
final class FauxFournisseurIdentite implements AutoCloseable {

    static final String CLIENT_ID = "park-and-see";
    static final String CLIENT_SECRET = "secret-de-test";
    static final String ADRESSE_RETOUR = "http://localhost:3000/api/auth/sso/retour";

    /** Un code d'autorisation délivré : le défi PKCE de la demande, et l'ID token qui sera remis en échange. */
    private record Autorisation(String challenge, Map<String, Object> claims, boolean signerAvecAutreCle,
                                String jetonBrut) {
    }

    private final HttpServer serveur;
    private final RSAKey cle;
    private final RSAKey cleInconnue;
    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, Autorisation> codes = new ConcurrentHashMap<>();
    /** Les formulaires reçus par /token, dans l'ordre. */
    final List<Map<String, String>> demandesDeJetons = new CopyOnWriteArrayList<>();
    private volatile boolean enPanne;
    private volatile Duration lenteur = Duration.ZERO;
    private volatile String emetteurPublie;
    private final ExecutorService executeur = Executors.newCachedThreadPool();

    FauxFournisseurIdentite() {
        try {
            cle = new RSAKeyGenerator(2048).keyID("cle-de-test").generate();
            cleInconnue = new RSAKeyGenerator(2048).keyID("cle-de-test").generate();
            serveur = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        serveur.createContext("/.well-known/openid-configuration", echange -> repondre(echange, 200, Map.of(
                "issuer", emetteurPublie != null ? emetteurPublie : emetteur(),
                "authorization_endpoint", emetteur() + "/authorize",
                "token_endpoint", emetteur() + "/token",
                "jwks_uri", emetteur() + "/jwks")));
        serveur.createContext("/jwks", echange -> repondre(echange, 200, new JWKSet(cle.toPublicJWK()).toJSONObject()));
        serveur.createContext("/token", this::jetons);
        // Plusieurs requêtes à la fois : une réponse ralentie ne bloque pas les tests suivants.
        serveur.setExecutor(executeur);
        serveur.start();
    }

    String emetteur() {
        return "http://localhost:" + serveur.getAddress().getPort();
    }

    /** Toutes les routes répondent 503 : le fournisseur est en panne. */
    void mettreEnPanne(boolean panne) {
        this.enPanne = panne;
    }

    /** L'émetteur annoncé dans la configuration publiée (null : le vrai) ; un autre émetteur doit être refusé. */
    void publierEmetteur(String emetteur) {
        this.emetteurPublie = emetteur;
    }

    /** Chaque réponse attend ce délai : le fournisseur est surchargé. */
    void ralentir(Duration lenteur) {
        this.lenteur = lenteur;
    }

    /** Les claims d'un ID token valide pour cette demande ; le test peut les modifier avant {@link #autoriser}. */
    Map<String, Object> claims(String sujet, String email, String nonce) {
        Map<String, Object> claims = new LinkedHashMap<>();
        Instant maintenant = Instant.now();
        claims.put("iss", emetteur());
        claims.put("aud", List.of(CLIENT_ID));
        claims.put("sub", sujet);
        claims.put("iat", Date.from(maintenant));
        claims.put("exp", Date.from(maintenant.plusSeconds(300)));
        claims.put("nonce", nonce);
        claims.put("email", email);
        claims.put("email_verified", true);
        claims.put("given_name", "Claire");
        claims.put("family_name", "Lefèvre");
        return claims;
    }

    /** L'utilisateur s'est connecté chez le fournisseur : le code d'autorisation de la demande. */
    String autoriser(String challenge, Map<String, Object> claims) {
        return autoriser(challenge, claims, false);
    }

    /** Comme {@link #autoriser(String, Map)}, l'ID token pouvant être signé par une clé que le fournisseur ne publie pas. */
    String autoriser(String challenge, Map<String, Object> claims, boolean signerAvecAutreCle) {
        String code = UUID.randomUUID().toString();
        codes.put(code, new Autorisation(challenge, claims, signerAvecAutreCle, null));
        return code;
    }

    /** Le fournisseur remettra cet ID token tel quel (par exemple un jeton non signé, à refuser). */
    String autoriserAvecJeton(String challenge, String idToken) {
        String code = UUID.randomUUID().toString();
        codes.put(code, new Autorisation(challenge, Map.of(), false, idToken));
        return code;
    }

    private void jetons(HttpExchange echange) throws IOException {
        if (enPanne) {
            repondre(echange, 503, Map.of("error", "temporarily_unavailable"));
            return;
        }
        Map<String, String> formulaire = formulaire(new String(echange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        demandesDeJetons.add(formulaire);
        Autorisation autorisation = codes.remove(formulaire.getOrDefault("code", ""));
        boolean clientValide = CLIENT_ID.equals(formulaire.get("client_id"))
                && CLIENT_SECRET.equals(formulaire.get("client_secret"));
        if (!clientValide) {
            repondre(echange, 401, Map.of("error", "invalid_client"));
            return;
        }
        if (autorisation == null || !"authorization_code".equals(formulaire.get("grant_type"))
                || !ADRESSE_RETOUR.equals(formulaire.get("redirect_uri"))
                || !autorisation.challenge().equals(defi(formulaire.getOrDefault("code_verifier", "")))) {
            repondre(echange, 400, Map.of("error", "invalid_grant"));
            return;
        }
        repondre(echange, 200, Map.of(
                "access_token", "jeton-d-acces-de-test",
                "token_type", "Bearer",
                "expires_in", 300,
                "id_token", autorisation.jetonBrut() != null ? autorisation.jetonBrut()
                        : signer(autorisation.claims(), autorisation.signerAvecAutreCle() ? cleInconnue : cle)));
    }

    private static String signer(Map<String, Object> claims, RSAKey cle) {
        try {
            JWTClaimsSet.Builder contenu = new JWTClaimsSet.Builder();
            claims.forEach(contenu::claim);
            SignedJWT jeton = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(cle.getKeyID())
                    .type(JOSEObjectType.JWT).build(), contenu.build());
            jeton.sign(new RSASSASigner(cle));
            return jeton.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** PKCE S256 : BASE64URL(SHA-256(vérificateur)). */
    static String defi(String verificateur) {
        try {
            byte[] empreinte = MessageDigest.getInstance("SHA-256").digest(verificateur.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(empreinte);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void repondre(HttpExchange echange, int statut, Object corps) {
        try (echange) {
            if (!lenteur.isZero()) Thread.sleep(lenteur.toMillis());
            int code = enPanne ? 503 : statut;
            byte[] octets = json.writeValueAsBytes(enPanne ? Map.of("error", "temporarily_unavailable") : corps);
            echange.getResponseHeaders().add("Content-Type", "application/json");
            echange.sendResponseHeaders(code, octets.length);
            echange.getResponseBody().write(octets);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static Map<String, String> formulaire(String corps) {
        if (corps.isBlank()) return Collections.emptyMap();
        Map<String, String> champs = new LinkedHashMap<>();
        for (String paire : corps.split("&")) {
            int egal = paire.indexOf('=');
            String nom = URLDecoder.decode(egal < 0 ? paire : paire.substring(0, egal), StandardCharsets.UTF_8);
            String valeur = egal < 0 ? "" : URLDecoder.decode(paire.substring(egal + 1), StandardCharsets.UTF_8);
            champs.put(nom, valeur);
        }
        return champs;
    }

    @Override
    public void close() {
        serveur.stop(0);
        executeur.shutdownNow();
    }
}
