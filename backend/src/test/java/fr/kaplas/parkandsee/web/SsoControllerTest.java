package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.service.SsoService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US15 - Connexion par le compte professionnel (SCRUM-74) : parcours complet avec un faux fournisseur d'identité
 * OpenID Connect ({@link FauxFournisseurIdentite}). Le test joue le navigateur : départ vers le fournisseur, retour
 * avec le code, puis échange du code contre une session. Chaque test est annulé à la fin (@Transactional).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SsoControllerTest {

    static final FauxFournisseurIdentite FOURNISSEUR = new FauxFournisseurIdentite();

    @DynamicPropertySource
    static void configurerSso(DynamicPropertyRegistry proprietes) {
        proprietes.add("parkandsee.sso.active", () -> "true");
        proprietes.add("parkandsee.sso.libelle", () -> "Compte Capgemini");
        proprietes.add("parkandsee.sso.issuer", FOURNISSEUR::emetteur);
        proprietes.add("parkandsee.sso.client-id", () -> FauxFournisseurIdentite.CLIENT_ID);
        proprietes.add("parkandsee.sso.client-secret", () -> FauxFournisseurIdentite.CLIENT_SECRET);
        proprietes.add("parkandsee.sso.redirect-uri", () -> FauxFournisseurIdentite.ADRESSE_RETOUR);
        proprietes.add("parkandsee.sso.url-frontend", () -> "http://localhost:3000");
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

    @Test
    void indiqueALEcranDeConnexionQueLeSsoEstPropose() throws Exception {
        mockMvc.perform(get("/api/auth/sso/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(true))
                .andExpect(jsonPath("$.libelle").value("Compte Capgemini"))
                // Rien de la configuration du fournisseur n'est exposé.
                .andExpect(jsonPath("$.clientSecret").doesNotExist())
                .andExpect(jsonPath("$.issuer").doesNotExist());
    }

    @Test
    void envoieLeNavigateurChezLeFournisseurAvecStateNonceEtPkce() throws Exception {
        MvcResult reponse = mockMvc.perform(get("/api/auth/sso/autorisation"))
                .andExpect(status().isFound())
                .andReturn();

        URI adresse = URI.create(reponse.getResponse().getHeader(HttpHeaders.LOCATION));
        assertThat(adresse.toString()).startsWith(FOURNISSEUR.emetteur() + "/authorize?");
        Map<String, String> parametres = parametres(adresse);
        assertThat(parametres).containsEntry("response_type", "code")
                .containsEntry("client_id", FauxFournisseurIdentite.CLIENT_ID)
                .containsEntry("redirect_uri", FauxFournisseurIdentite.ADRESSE_RETOUR)
                .containsEntry("code_challenge_method", "S256");
        assertThat(parametres.get("scope").split(" ")).contains("openid", "email", "profile");
        assertThat(parametres.get("state")).hasSizeGreaterThanOrEqualTo(40);
        assertThat(parametres.get("nonce")).hasSizeGreaterThanOrEqualTo(40).isNotEqualTo(parametres.get("state"));
        assertThat(parametres.get("code_challenge")).hasSize(43);
        // Le secret de l'application ne passe jamais par le navigateur.
        assertThat(adresse.toString()).doesNotContain(FauxFournisseurIdentite.CLIENT_SECRET);

        // La demande est liée au navigateur par un cookie illisible en JavaScript.
        String cookie = reponse.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(cookie).startsWith("parkandsee_sso=" + parametres.get("state"))
                .contains("HttpOnly", "SameSite=Lax", "Path=/api/auth/sso", "Max-Age=600");
    }

    @Test
    void premiereConnexionCreeLeCompteSansInscriptionEtOuvreLaSession() throws Exception {
        long comptesAvant = utilisateurRepository.count();

        String jeton = connecterParSso("sujet-claire", "Claire.Lefevre@Capgemini.com", claims -> { });

        mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("claire.lefevre@capgemini.com"))
                .andExpect(jsonPath("$.prenom").value("Claire"))
                .andExpect(jsonPath("$.nom").value("Lefèvre"))
                .andExpect(jsonPath("$.role").value("CONDUCTEUR"));
        assertThat(utilisateurRepository.count()).isEqualTo(comptesAvant + 1);
        Utilisateur cree = utilisateurRepository.findBySsoSujet("sujet-claire").orElseThrow();
        // Pas de mot de passe : le compte ne peut pas être ouvert par la connexion classique avec un mot de passe deviné.
        assertThat(cree.getMotDePasseHash()).isEqualTo(SsoService.SANS_MOT_DE_PASSE);
        mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"claire.lefevre@capgemini.com\", \"motDePasse\": \"" + SsoService.SANS_MOT_DE_PASSE + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void leServeurEchangeLeCodeAvecSonSecretEtLeVerificateurPkce() throws Exception {
        FOURNISSEUR.demandesDeJetons.clear();

        connecterParSso("sujet-pkce", "pkce@capgemini.com", claims -> { });

        assertThat(FOURNISSEUR.demandesDeJetons).hasSize(1);
        Map<String, String> formulaire = FOURNISSEUR.demandesDeJetons.get(0);
        assertThat(formulaire).containsEntry("grant_type", "authorization_code")
                .containsEntry("client_id", FauxFournisseurIdentite.CLIENT_ID)
                .containsEntry("client_secret", FauxFournisseurIdentite.CLIENT_SECRET)
                .containsEntry("redirect_uri", FauxFournisseurIdentite.ADRESSE_RETOUR);
        assertThat(formulaire.get("code_verifier")).hasSizeGreaterThanOrEqualTo(43);
    }

    @Test
    void unCompteExistantAvecLeMemeEmailEstReliePlutotQueRecree() throws Exception {
        Utilisateur existant = utilisateurRepository.save(new Utilisateur("Durand", "Sami", "sami.sso@capgemini.com",
                passwordEncoder.encode("mot-de-passe-existant"), Role.AGENT));
        long comptesAvant = utilisateurRepository.count();

        String jeton = connecterParSso("sujet-sami", "sami.sso@capgemini.com", claims -> { });

        assertThat(utilisateurRepository.count()).isEqualTo(comptesAvant);
        mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(jsonPath("$.id").value(existant.getId()))
                // Le compte garde son rôle et son nom.
                .andExpect(jsonPath("$.role").value("AGENT"))
                .andExpect(jsonPath("$.prenom").value("Sami"));
        assertThat(utilisateurRepository.findById(existant.getId()).orElseThrow().getSsoSujet()).isEqualTo("sujet-sami");
        // Le mot de passe du compte reste utilisable : la connexion classique est toujours possible.
        mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"sami.sso@capgemini.com\", \"motDePasse\": \"mot-de-passe-existant\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void lesConnexionsSuivantesRetrouventLeCompteParSonIdentifiantSso() throws Exception {
        String premier = connecterParSso("sujet-ines", "ines@capgemini.com", claims -> { });
        Long id = idDuCompte(premier);
        long comptesAvant = utilisateurRepository.count();

        // L'e-mail a changé dans l'annuaire : c'est le même compte professionnel (même "sub").
        String second = connecterParSso("sujet-ines", "ines.martin@capgemini.com", claims -> { });

        assertThat(idDuCompte(second)).isEqualTo(id);
        assertThat(second).isNotEqualTo(premier);
        assertThat(utilisateurRepository.count()).isEqualTo(comptesAvant);
        // L'e-mail du compte n'est pas modifié : le nouvel e-mail pourrait être celui d'un autre compte.
        assertThat(utilisateurRepository.findById(id).orElseThrow().getEmail()).isEqualTo("ines@capgemini.com");
    }

    @Test
    void leRetourRedirigeVersLApplicationAvecUnCodeDEchangeEtEffaceLeCookie() throws Exception {
        DemandeSso demande = demarrer();
        String code = FOURNISSEUR.autoriser(demande.challenge(),
                FOURNISSEUR.claims("sujet-noa", "noa@capgemini.com", demande.nonce()));

        MvcResult retour = retour(code, demande);

        URI application = URI.create(retour.getResponse().getHeader(HttpHeaders.LOCATION));
        assertThat(application.toString()).startsWith("http://localhost:3000/connexion/sso?code=");
        // Le jeton de session n'est jamais dans l'adresse : seulement un code d'échange à usage unique.
        assertThat(parametres(application)).containsOnlyKeys("code");
        assertThat(retour.getResponse().getHeader(HttpHeaders.SET_COOKIE)).startsWith("parkandsee_sso=;").contains("Max-Age=0");
    }

    /** Parcours complet du navigateur ; renvoie le jeton de session ouvert. */
    private String connecterParSso(String sujet, String email, Consumer<Map<String, Object>> modifier) throws Exception {
        DemandeSso demande = demarrer();
        Map<String, Object> claims = FOURNISSEUR.claims(sujet, email, demande.nonce());
        modifier.accept(claims);
        String code = FOURNISSEUR.autoriser(demande.challenge(), claims);

        URI application = URI.create(retour(code, demande).getResponse().getHeader(HttpHeaders.LOCATION));
        assertThat(application.getPath()).isEqualTo("/connexion/sso");
        String reponse = mockMvc.perform(post("/api/auth/sso/echange").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"" + parametres(application).get("code") + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jeton").isNotEmpty())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(reponse, "$.jeton");
    }

    private Long idDuCompte(String jeton) throws Exception {
        String reponse = mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    /** Une demande partie vers le fournisseur : ses paramètres et le cookie posé dans le navigateur. */
    record DemandeSso(String state, String nonce, String challenge, Cookie cookie) {
    }

    private DemandeSso demarrer() throws Exception {
        MvcResult reponse = mockMvc.perform(get("/api/auth/sso/autorisation")).andExpect(status().isFound()).andReturn();
        Map<String, String> parametres = parametres(URI.create(reponse.getResponse().getHeader(HttpHeaders.LOCATION)));
        return new DemandeSso(parametres.get("state"), parametres.get("nonce"), parametres.get("code_challenge"),
                reponse.getResponse().getCookie("parkandsee_sso"));
    }

    private MvcResult retour(String code, DemandeSso demande) throws Exception {
        return mockMvc.perform(get("/api/auth/sso/retour").param("code", code).param("state", demande.state())
                        .cookie(demande.cookie()))
                .andExpect(status().isFound())
                .andReturn();
    }

    private static Map<String, String> parametres(URI adresse) {
        MultiValueMap<String, String> brut = UriComponentsBuilder.fromUri(adresse).build().getQueryParams();
        return brut.toSingleValueMap().entrySet().stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
                entree -> URLDecoder.decode(entree.getValue(), StandardCharsets.UTF_8)));
    }
}
