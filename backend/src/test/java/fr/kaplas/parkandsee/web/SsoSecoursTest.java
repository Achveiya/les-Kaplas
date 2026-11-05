package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.service.FournisseurIdentite;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US15 - Mode de connexion classique de secours (SCRUM-75) : quand le fournisseur d'identité est en panne ou trop
 * lent, le SSO échoue vite et renvoie à l'écran de connexion, où la connexion par e-mail et mot de passe fonctionne.
 * Un compte créé par SSO peut définir un mot de passe de secours. Chaque test est annulé à la fin (@Transactional).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SsoSecoursTest {

    static final FauxFournisseurIdentite FOURNISSEUR = new FauxFournisseurIdentite();
    private static final Duration DELAI_RESEAU = Duration.ofSeconds(1);

    @DynamicPropertySource
    static void configurerSso(DynamicPropertyRegistry proprietes) {
        proprietes.add("parkandsee.sso.active", () -> "true");
        proprietes.add("parkandsee.sso.issuer", FOURNISSEUR::emetteur);
        proprietes.add("parkandsee.sso.client-id", () -> FauxFournisseurIdentite.CLIENT_ID);
        proprietes.add("parkandsee.sso.client-secret", () -> FauxFournisseurIdentite.CLIENT_SECRET);
        proprietes.add("parkandsee.sso.redirect-uri", () -> FauxFournisseurIdentite.ADRESSE_RETOUR);
        proprietes.add("parkandsee.sso.url-frontend", () -> "http://localhost:3000");
        proprietes.add("parkandsee.sso.delai-reseau", DELAI_RESEAU::toString);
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
    private FournisseurIdentite fournisseurIdentite;

    private NavigateurSso navigateur;

    @BeforeEach
    void retablirLeFournisseur() {
        FOURNISSEUR.mettreEnPanne(false);
        FOURNISSEUR.ralentir(Duration.ZERO);
        // La configuration du fournisseur est gardée après la première lecture : chaque test repart de zéro.
        ReflectionTestUtils.setField(fournisseurIdentite, "metadonnees", null);
        ReflectionTestUtils.setField(fournisseurIdentite, "decodeur", null);
        navigateur = new NavigateurSso(mockMvc, FOURNISSEUR);
    }

    @Test
    void fournisseurEnPanneRenvoieALEcranDeConnexionAvecLaRaison() throws Exception {
        FOURNISSEUR.mettreEnPanne(true);

        URI adresse = URI.create(mockMvc.perform(get("/api/auth/sso/autorisation"))
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION));

        assertThat(adresse.toString()).startsWith("http://localhost:3000/connexion?");
        assertThat(NavigateurSso.raisonDEchec(adresse)).isEqualTo("FOURNISSEUR_INJOIGNABLE");
    }

    @Test
    void unFournisseurQuiTombeEnPanneApresUneConnexionReussieEstDetecteAvantDYEnvoyerLUtilisateur() throws Exception {
        // Une première connexion a fait lire (et garder) la configuration du fournisseur.
        navigateur.connecter("sujet-avant-panne", "avant.panne@capgemini.com", claims -> { });
        FOURNISSEUR.mettreEnPanne(true);

        // Le navigateur n'est pas envoyé vers un fournisseur qui ne répond pas : il reste dans l'application.
        URI adresse = URI.create(mockMvc.perform(get("/api/auth/sso/autorisation"))
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION));

        assertThat(adresse.toString()).startsWith("http://localhost:3000/connexion?");
        assertThat(NavigateurSso.raisonDEchec(adresse)).isEqualTo("FOURNISSEUR_INJOIGNABLE");

        // Le fournisseur revient : le SSO fonctionne de nouveau, sans redémarrer le serveur.
        FOURNISSEUR.mettreEnPanne(false);
        navigateur.connecter("sujet-apres-panne", "apres.panne@capgemini.com", claims -> { });
    }

    @Test
    void unFournisseurTropLentEchoueAuBoutDuDelaiSansBloquerLUtilisateur() throws Exception {
        FOURNISSEUR.ralentir(Duration.ofSeconds(4));
        long debut = System.nanoTime();

        URI adresse = URI.create(mockMvc.perform(get("/api/auth/sso/autorisation"))
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION));

        assertThat(Duration.ofNanos(System.nanoTime() - debut)).isLessThan(Duration.ofMillis(3500));
        assertThat(NavigateurSso.raisonDEchec(adresse)).isEqualTo("FOURNISSEUR_INJOIGNABLE");
    }

    @Test
    void unePanneEntreLeDepartEtLeRetourRenvoieAussiALaConnexionClassique() throws Exception {
        NavigateurSso.Demande demande = navigateur.demarrer();
        String code = FOURNISSEUR.autoriser(demande.challenge(),
                FOURNISSEUR.claims("sujet-panne", "panne@capgemini.com", demande.nonce()));
        FOURNISSEUR.mettreEnPanne(true);

        assertThat(NavigateurSso.raisonDEchec(navigateur.retour(code, demande))).isEqualTo("FOURNISSEUR_INJOIGNABLE");
        assertThat(utilisateurRepository.findBySsoSujet("sujet-panne")).isEmpty();
    }

    @Test
    void laConnexionClassiqueFonctionnePendantLaPanneDuFournisseur() throws Exception {
        utilisateurRepository.save(new Utilisateur("Martin", "Camille", "camille.secours@capgemini.com",
                passwordEncoder.encode("mot-de-passe-secours"), Role.CONDUCTEUR));
        FOURNISSEUR.mettreEnPanne(true);
        mockMvc.perform(get("/api/auth/sso/autorisation")).andExpect(status().isFound());

        mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"camille.secours@capgemini.com\", \"motDePasse\": \"mot-de-passe-secours\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jeton").isNotEmpty())
                .andExpect(jsonPath("$.utilisateur.motDePasseDefini").value(true));
    }

    @Test
    void unCompteCreeParSsoDefinitUnMotDePasseDeSecoursPuisSeConnecteSansSso() throws Exception {
        String jeton = navigateur.connecter("sujet-lea", "lea@capgemini.com", claims -> { });
        mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(jsonPath("$.motDePasseDefini").value(false));

        // Pas d'ancien mot de passe à donner : le compte n'en a pas encore.
        mockMvc.perform(patch("/api/auth/moi/mot-de-passe").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nouveauMotDePasse\": \"secours-de-lea\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(jsonPath("$.motDePasseDefini").value(true));

        // Le fournisseur tombe en panne : Léa se connecte avec son e-mail et son mot de passe de secours.
        FOURNISSEUR.mettreEnPanne(true);
        mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"lea@capgemini.com\", \"motDePasse\": \"secours-de-lea\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.utilisateur.email").value("lea@capgemini.com"));
    }

    @Test
    void unMotDePasseDeSecoursDejaDefiniNeSeChangeQuAvecLAncien() throws Exception {
        String jeton = navigateur.connecter("sujet-hugo", "hugo@capgemini.com", claims -> { });
        mockMvc.perform(patch("/api/auth/moi/mot-de-passe").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nouveauMotDePasse\": \"premier-secours\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(patch("/api/auth/moi/mot-de-passe").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nouveauMotDePasse\": \"second-secours\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ANCIEN_MOT_DE_PASSE_INCORRECT"));
        mockMvc.perform(patch("/api/auth/moi/mot-de-passe").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ancienMotDePasse\": \"premier-secours\", \"nouveauMotDePasse\": \"second-secours\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void unCompteAvecMotDePasseDoitToujoursDonnerLAncien() throws Exception {
        utilisateurRepository.save(new Utilisateur("Roux", "Nathalie", "nathalie.secours@capgemini.com",
                passwordEncoder.encode("mot-de-passe-actuel"), Role.GESTIONNAIRE));
        String jeton = com.jayway.jsonpath.JsonPath.read(mockMvc.perform(post("/api/auth/connexion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"nathalie.secours@capgemini.com\", \"motDePasse\": \"mot-de-passe-actuel\"}"))
                .andReturn().getResponse().getContentAsString(), "$.jeton");

        mockMvc.perform(patch("/api/auth/moi/mot-de-passe").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nouveauMotDePasse\": \"nouveau-mot-de-passe\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ANCIEN_MOT_DE_PASSE_INCORRECT"));
    }
}
