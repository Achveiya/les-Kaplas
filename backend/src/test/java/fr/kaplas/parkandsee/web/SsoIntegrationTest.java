package fr.kaplas.parkandsee.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.service.FournisseurIdentite;
import fr.kaplas.parkandsee.service.SsoService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US15 - Tests d'intégration du SSO (SCRUM-76), contre un faux fournisseur d'identité OpenID Connect
 * ({@link FauxFournisseurIdentite}) : le critère d'acceptation (un gestionnaire accède directement à son écran avec son
 * compte professionnel, sans créer de compte) et tous les cas où la connexion doit être refusée. Après chaque refus,
 * aucun compte n'est créé ni relié et aucune session n'est ouverte. Chaque test est annulé à la fin (@Transactional).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class SsoIntegrationTest {

    static final FauxFournisseurIdentite FOURNISSEUR = new FauxFournisseurIdentite();

    @DynamicPropertySource
    static void configurerSso(DynamicPropertyRegistry proprietes) {
        proprietes.add("parkandsee.sso.active", () -> "true");
        proprietes.add("parkandsee.sso.issuer", FOURNISSEUR::emetteur);
        proprietes.add("parkandsee.sso.client-id", () -> FauxFournisseurIdentite.CLIENT_ID);
        proprietes.add("parkandsee.sso.client-secret", () -> FauxFournisseurIdentite.CLIENT_SECRET);
        proprietes.add("parkandsee.sso.redirect-uri", () -> FauxFournisseurIdentite.ADRESSE_RETOUR);
        proprietes.add("parkandsee.sso.url-frontend", () -> "http://localhost:3000");
        proprietes.add("parkandsee.sso.claim-roles", () -> "groups");
        proprietes.add("parkandsee.sso.valeur-gestionnaire", () -> "parking-gestion");
        proprietes.add("parkandsee.sso.valeur-agent", () -> "parking-agents");
    }

    @AfterAll
    static void arreterFournisseur() {
        FOURNISSEUR.close();
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SsoService ssoService;

    @Autowired
    private FournisseurIdentite fournisseurIdentite;

    private NavigateurSso navigateur;
    private long comptesAvant;

    @BeforeEach
    void preparer() {
        navigateur = new NavigateurSso(mockMvc, FOURNISSEUR);
        FOURNISSEUR.publierEmetteur(null);
        FOURNISSEUR.demandesDeJetons.clear();
        comptesAvant = utilisateurRepository.count();
    }

    @AfterEach
    void retablir() {
        ReflectionTestUtils.setField(ssoService, "horloge", Clock.systemUTC());
        ReflectionTestUtils.setField(fournisseurIdentite, "metadonnees", null);
        ReflectionTestUtils.setField(fournisseurIdentite, "decodeur", null);
    }

    // --- Critère d'acceptation -------------------------------------------------------------------------------------

    @Test
    void unGestionnaireAccedeDirectementASonEcranAvecSonCompteProfessionnel() throws Exception {
        String jeton = navigateur.connecter("sujet-gestion", "gestion@capgemini.com",
                claims -> claims.put("groups", List.of("tous", "parking-gestion")));

        // Aucune inscription : le compte a été créé à la connexion, avec le rôle donné par l'annuaire.
        assertThat(utilisateurRepository.count()).isEqualTo(comptesAvant + 1);
        mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(jsonPath("$.role").value("GESTIONNAIRE"));
        // Son écran (allocations des places, SCRUM-26) lui est ouvert tout de suite.
        mockMvc.perform(get("/api/allocations").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(status().isOk());
    }

    @Test
    void unAgentDeLAnnuaireArriveAvecLeRoleAgent() throws Exception {
        String jeton = navigateur.connecter("sujet-agent", "agent@capgemini.com",
                claims -> claims.put("groups", List.of("parking-agents")));

        mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(jsonPath("$.role").value("AGENT"));
        mockMvc.perform(get("/api/allocations").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(status().isForbidden());
    }

    @Test
    void laSessionOuverteParSsoEstUneSessionOrdinaire() throws Exception {
        String jeton = navigateur.connecter("sujet-session", "session@capgemini.com", claims -> { });

        mockMvc.perform(post("/api/auth/deconnexion").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(status().isUnauthorized());
    }

    // --- ID token refusé ------------------------------------------------------------------------------------------

    @Test
    void refuseUnIdTokenSigneParUneCleQueLeFournisseurNePubliePas() throws Exception {
        NavigateurSso.Demande demande = navigateur.demarrer();
        String code = FOURNISSEUR.autoriser(demande.challenge(),
                FOURNISSEUR.claims("sujet-faux", "faux@capgemini.com", demande.nonce()), true);

        assertRefus(navigateur.retour(code, demande), "JETON_INVALIDE");
    }

    @Test
    void refuseUnIdTokenNonSigne() throws Exception {
        NavigateurSso.Demande demande = navigateur.demarrer();
        String nonSigne = jetonNonSigne(Map.of("iss", FOURNISSEUR.emetteur(), "aud", FauxFournisseurIdentite.CLIENT_ID,
                "sub", "sujet-none", "exp", Instant.now().plusSeconds(300).getEpochSecond(), "nonce", demande.nonce(),
                "email", "none@capgemini.com", "email_verified", true));
        String code = FOURNISSEUR.autoriserAvecJeton(demande.challenge(), nonSigne);

        assertRefus(navigateur.retour(code, demande), "JETON_INVALIDE");
    }

    @Test
    void refuseUnIdTokenDUnAutreEmetteur() throws Exception {
        assertRefusDuJeton(claims -> claims.put("iss", "https://autre-fournisseur.exemple.fr"));
    }

    @Test
    void refuseUnIdTokenDestineAUneAutreApplication() throws Exception {
        assertRefusDuJeton(claims -> claims.put("aud", List.of("autre-application")));
    }

    @Test
    void refuseUnIdTokenExpire() throws Exception {
        assertRefusDuJeton(claims -> {
            claims.put("iat", Date.from(Instant.now().minusSeconds(900)));
            claims.put("exp", Date.from(Instant.now().minusSeconds(120)));
        });
    }

    @Test
    void refuseUnIdTokenSansExpiration() throws Exception {
        assertRefusDuJeton(claims -> claims.remove("exp"));
    }

    @Test
    void refuseUnIdTokenEmisPourUneAutreDemande() throws Exception {
        // Le jeton porte le nonce d'une autre demande (rejeu d'un jeton intercepté).
        NavigateurSso.Demande autre = navigateur.demarrer();
        NavigateurSso.Demande demande = navigateur.demarrer();
        String code = FOURNISSEUR.autoriser(demande.challenge(),
                FOURNISSEUR.claims("sujet-rejeu", "rejeu@capgemini.com", autre.nonce()));

        assertRefus(navigateur.retour(code, demande), "JETON_INVALIDE");
    }

    // --- Demande refusée ------------------------------------------------------------------------------------------

    @Test
    void refuseUnRetourSansLeCookieDuNavigateurQuiALanceLaDemande() throws Exception {
        NavigateurSso.Demande demande = navigateur.demarrer();
        String code = FOURNISSEUR.autoriser(demande.challenge(),
                FOURNISSEUR.claims("sujet-csrf", "csrf@capgemini.com", demande.nonce()));

        NavigateurSso.Demande sansCookie = new NavigateurSso.Demande(demande.state(), demande.nonce(), demande.challenge(), null);
        assertRefus(navigateur.retour(code, sansCookie), "DEMANDE_INVALIDE");
        // Le code n'a même pas été présenté au fournisseur.
        assertThat(FOURNISSEUR.demandesDeJetons).isEmpty();
    }

    @Test
    void refuseUnRetourDontLeStateNeCorrespondPasAuCookie() throws Exception {
        NavigateurSso.Demande victime = navigateur.demarrer();
        NavigateurSso.Demande attaquant = navigateur.demarrer();
        String code = FOURNISSEUR.autoriser(attaquant.challenge(),
                FOURNISSEUR.claims("sujet-attaquant", "attaquant@capgemini.com", attaquant.nonce()));

        // Le navigateur de la victime reçoit le retour de la demande de l'attaquant (connexion forcée).
        NavigateurSso.Demande melangee = new NavigateurSso.Demande(attaquant.state(), attaquant.nonce(),
                attaquant.challenge(), victime.cookie());
        assertRefus(navigateur.retour(code, melangee), "DEMANDE_INVALIDE");
        assertThat(FOURNISSEUR.demandesDeJetons).isEmpty();
    }

    @Test
    void uneDemandeNeSertQuUneFois() throws Exception {
        NavigateurSso.Demande demande = navigateur.demarrer();
        String code = FOURNISSEUR.autoriser(demande.challenge(),
                FOURNISSEUR.claims("sujet-double", "double@capgemini.com", demande.nonce()));
        assertThat(navigateur.retour(code, demande).getPath()).isEqualTo("/connexion/sso");

        assertRefus(navigateur.retour(code, demande), "DEMANDE_INVALIDE", comptesAvant + 1);
    }

    @Test
    void uneDemandeExpireAuBoutDeDixMinutes() throws Exception {
        NavigateurSso.Demande demande = navigateur.demarrer();
        String code = FOURNISSEUR.autoriser(demande.challenge(),
                FOURNISSEUR.claims("sujet-lent", "lent@capgemini.com", demande.nonce()));
        avancerLHorloge(Duration.ofMinutes(10).plusSeconds(1));

        assertRefus(navigateur.retour(code, demande), "DEMANDE_EXPIREE");
        assertThat(FOURNISSEUR.demandesDeJetons).isEmpty();
    }

    @Test
    void unRefusChezLeFournisseurRenvoieALaConnexion() throws Exception {
        NavigateurSso.Demande demande = navigateur.demarrer();

        URI adresse = URI.create(mockMvc.perform(get("/api/auth/sso/retour").param("state", demande.state())
                        .param("error", "access_denied").cookie(demande.cookie()))
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION));

        assertRefus(adresse, "REFUS_FOURNISSEUR");
        assertThat(FOURNISSEUR.demandesDeJetons).isEmpty();
    }

    @Test
    void unCodeQueLeFournisseurNAPasDelivrePourCetteDemandeEstRefuse() throws Exception {
        // PKCE : le code a été délivré pour le défi d'une autre demande, le vérificateur de celle-ci ne correspond pas.
        NavigateurSso.Demande autre = navigateur.demarrer();
        NavigateurSso.Demande demande = navigateur.demarrer();
        String code = FOURNISSEUR.autoriser(autre.challenge(),
                FOURNISSEUR.claims("sujet-pkce", "pkce@capgemini.com", demande.nonce()));

        assertRefus(navigateur.retour(code, demande), "ECHANGE_REFUSE");
    }

    @Test
    void unFournisseurQuiAnnonceUnAutreEmetteurEstRefuse() throws Exception {
        FOURNISSEUR.publierEmetteur("https://usurpateur.exemple.fr");

        URI adresse = URI.create(mockMvc.perform(get("/api/auth/sso/autorisation"))
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION));

        assertRefus(adresse, "CONFIGURATION_SSO_INVALIDE");
    }

    // --- Compte non reconnu ---------------------------------------------------------------------------------------

    @Test
    void unEmailNonVerifieNeReliePasUnCompteExistant() throws Exception {
        Utilisateur existant = utilisateurRepository.save(new Utilisateur("Petit", "Jade", "jade@capgemini.com",
                passwordEncoder.encode("mot-de-passe-de-jade"), Role.GESTIONNAIRE));
        comptesAvant = utilisateurRepository.count();

        assertRefusDuJeton("sujet-usurpation", "jade@capgemini.com",
                claims -> claims.put("email_verified", false), "EMAIL_NON_VERIFIE");
        assertThat(utilisateurRepository.findById(existant.getId()).orElseThrow().getSsoSujet()).isNull();
    }

    @Test
    void unIdTokenSansEmailEstRefuse() throws Exception {
        assertRefusDuJeton("sujet-sans-email", "x@capgemini.com", claims -> claims.remove("email"), "EMAIL_ABSENT");
    }

    @Test
    void unCompteDejaRelieAUnAutreCompteProfessionnelNEstPasRepris() throws Exception {
        Utilisateur relie = new Utilisateur("Garcia", "Tom", "tom@capgemini.com",
                passwordEncoder.encode("mot-de-passe-de-tom"), Role.CONDUCTEUR);
        relie.setSsoSujet("sujet-tom");
        utilisateurRepository.save(relie);
        comptesAvant = utilisateurRepository.count();

        assertRefusDuJeton("sujet-autre", "tom@capgemini.com", claims -> { }, "COMPTE_DEJA_LIE");
        assertThat(utilisateurRepository.findById(relie.getId()).orElseThrow().getSsoSujet()).isEqualTo("sujet-tom");
    }

    // --- Code d'échange --------------------------------------------------------------------------------------------

    @Test
    void leCodeDEchangeNeSertQuUneFois() throws Exception {
        String code = codeDEchange("sujet-echange", "echange@capgemini.com");

        echanger(code).andExpect(status().isOk());
        echanger(code).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("CODE_SSO_INVALIDE"));
    }

    @Test
    void leCodeDEchangeExpireAuBoutDUneMinute() throws Exception {
        String code = codeDEchange("sujet-expire", "expire@capgemini.com");
        avancerLHorloge(Duration.ofMinutes(1).plusSeconds(1));

        echanger(code).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("CODE_SSO_INVALIDE"));
    }

    @Test
    void unCodeDEchangeInventeEstRefuse() throws Exception {
        echanger("code-invente").andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/sso/echange").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    // --- Journal --------------------------------------------------------------------------------------------------

    @Test
    void niLeSecretNiLesJetonsNeSontJournalises(CapturedOutput journal) throws Exception {
        navigateur.connecter("sujet-journal", "journal@capgemini.com", claims -> { });
        comptesAvant = utilisateurRepository.count();
        assertRefusDuJeton(claims -> claims.put("aud", List.of("autre-application")));

        assertThat(journal.getAll()).contains("Connexion SSO impossible (JETON_INVALIDE)")
                .doesNotContain(FauxFournisseurIdentite.CLIENT_SECRET)
                .doesNotContain("eyJ");
    }

    // --- Outils ---------------------------------------------------------------------------------------------------

    /** Un ID token valide sauf ce que {@code modifier} change : le retour doit être refusé (JETON_INVALIDE). */
    private void assertRefusDuJeton(Consumer<Map<String, Object>> modifier) throws Exception {
        assertRefusDuJeton("sujet-refuse", "refuse@capgemini.com", modifier, "JETON_INVALIDE");
    }

    private void assertRefusDuJeton(String sujet, String email, Consumer<Map<String, Object>> modifier,
                                    String raison) throws Exception {
        NavigateurSso.Demande demande = navigateur.demarrer();
        Map<String, Object> claims = FOURNISSEUR.claims(sujet, email, demande.nonce());
        modifier.accept(claims);
        assertRefus(navigateur.retour(FOURNISSEUR.autoriser(demande.challenge(), claims), demande), raison);
        assertThat(utilisateurRepository.findBySsoSujet(sujet)).isEmpty();
    }

    private void assertRefus(URI adresse, String raison) {
        assertRefus(adresse, raison, comptesAvant);
    }

    /** Retour à l'écran de connexion classique avec cette raison, et aucun compte créé. */
    private void assertRefus(URI adresse, String raison, long comptesAttendus) {
        assertThat(adresse.toString()).startsWith("http://localhost:3000/connexion?");
        assertThat(NavigateurSso.raisonDEchec(adresse)).isEqualTo(raison);
        assertThat(utilisateurRepository.count()).isEqualTo(comptesAttendus);
    }

    /** Un retour réussi : le code d'échange remis à l'application web. */
    private String codeDEchange(String sujet, String email) throws Exception {
        NavigateurSso.Demande demande = navigateur.demarrer();
        URI application = navigateur.retour(FOURNISSEUR.autoriser(demande.challenge(),
                FOURNISSEUR.claims(sujet, email, demande.nonce())), demande);
        return NavigateurSso.parametres(application).get("code");
    }

    private ResultActions echanger(String code) throws Exception {
        return mockMvc.perform(post("/api/auth/sso/echange").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\": \"" + code + "\"}"));
    }

    private void avancerLHorloge(Duration duree) {
        ReflectionTestUtils.setField(ssoService, "horloge", Clock.offset(Clock.systemUTC(), duree));
    }

    /** Un JWT "alg": "none", sans signature. */
    private static String jetonNonSigne(Map<String, Object> claims) throws Exception {
        Base64.Encoder base64 = Base64.getUrlEncoder().withoutPadding();
        ObjectMapper json = new ObjectMapper();
        return base64.encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8)) + "."
                + base64.encodeToString(json.writeValueAsBytes(claims)) + ".";
    }
}
