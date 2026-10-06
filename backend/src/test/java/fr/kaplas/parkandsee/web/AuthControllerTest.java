package fr.kaplas.parkandsee.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.repository.SessionUtilisateurRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chaque test est annulé à la fin (@Transactional) : il ne laisse aucune donnée aux autres classes de test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AuthControllerTest {

    private static final String EMAIL = "lea.dupont@example.com";
    private static final String MOT_DE_PASSE = "Un-mot-de-passe-7";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private SessionUtilisateurRepository sessionRepository;

    @Test
    void inscritUnConducteurEtOuvreSaSession() throws Exception {
        inscrire("Léa", "Dupont", "  Lea.Dupont@Example.com ", MOT_DE_PASSE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jeton").isNotEmpty())
                .andExpect(jsonPath("$.utilisateur.prenom").value("Léa"))
                .andExpect(jsonPath("$.utilisateur.nom").value("Dupont"))
                .andExpect(jsonPath("$.utilisateur.email").value(EMAIL))
                .andExpect(jsonPath("$.utilisateur.role").value("CONDUCTEUR"))
                .andExpect(jsonPath("$.utilisateur.motDePasseHash").doesNotExist())
                .andExpect(content().string(not(containsString(MOT_DE_PASSE))));

        assertThat(utilisateurRepository.findByEmailIgnoreCase(EMAIL)).isPresent();
    }

    @Test
    void neGardeJamaisLeMotDePasseEnClairEnBase() throws Exception {
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE).andExpect(status().isCreated());

        Utilisateur utilisateur = utilisateurRepository.findByEmailIgnoreCase(EMAIL).orElseThrow();
        assertThat(utilisateur.getMotDePasseHash()).startsWith("$2").doesNotContain(MOT_DE_PASSE);
        // Le jeton non plus n'est pas conservé : seule son empreinte l'est.
        String jeton = jetonApresConnexion(EMAIL, MOT_DE_PASSE);
        assertThat(sessionRepository.findAll()).noneMatch(session -> session.getJetonHash().equals(jeton));
    }

    @Test
    void refuseUnEmailDejaUtilise() throws Exception {
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE).andExpect(status().isCreated());

        inscrire("Autre", "Personne", "LEA.DUPONT@example.com", "Un-autre-mot-de-passe")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_DEJA_UTILISE"));

        assertThat(utilisateurRepository.findAll()).filteredOn(u -> u.getEmail().equalsIgnoreCase(EMAIL)).hasSize(1);
    }

    @Test
    void refuseUneInscriptionInvalide() throws Exception {
        inscrire("Léa", "Dupont", "pas-un-email", MOT_DE_PASSE)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_INVALIDE"));
        inscrire("Léa", "Dupont", "", MOT_DE_PASSE)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_INVALIDE"));
        inscrire("Léa", "Dupont", EMAIL, "court")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MOT_DE_PASSE_INVALIDE"));
        inscrire("Léa", "Dupont", EMAIL, "x".repeat(73))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MOT_DE_PASSE_INVALIDE"));
        inscrire("  ", "Dupont", EMAIL, MOT_DE_PASSE)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CHAMP_INVALIDE"));
        mockMvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        assertThat(utilisateurRepository.findByEmailIgnoreCase(EMAIL)).isEmpty();
    }

    @Test
    void connecteAvecLesBonsIdentifiants() throws Exception {
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE).andExpect(status().isCreated());

        connecter("LEA.DUPONT@example.com", MOT_DE_PASSE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jeton").isNotEmpty())
                .andExpect(jsonPath("$.expireLe").exists())
                .andExpect(jsonPath("$.utilisateur.email").value(EMAIL))
                .andExpect(content().string(not(containsString(MOT_DE_PASSE))));
    }

    @Test
    void repondPareilPourUnMauvaisMotDePasseEtUnEmailInconnu() throws Exception {
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE).andExpect(status().isCreated());

        String mauvaisMotDePasse = connecter(EMAIL, "Pas-le-bon-mot-de-passe")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("IDENTIFIANTS_INCORRECTS"))
                .andReturn().getResponse().getContentAsString();
        String emailInconnu = connecter("inconnu@example.com", MOT_DE_PASSE)
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertThat(emailInconnu).isEqualTo(mauvaisMotDePasse);
        connecter(EMAIL, "").andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void neConnectePasUnCompteSansMotDePasseHache() throws Exception {
        // Compte créé avant l'authentification : son "hachage" n'en est pas un, aucun mot de passe ne doit l'ouvrir.
        utilisateurRepository.save(new Utilisateur("Ancien", "Compte", "ancien@example.com", "{noop}secret", Role.CONDUCTEUR));

        connecter("ancien@example.com", "secret").andExpect(status().isUnauthorized());
        connecter("ancien@example.com", "{noop}secret").andExpect(status().isUnauthorized());
    }

    @Test
    void refuseLAccesAuCompteSansJetonValide() throws Exception {
        mockMvc.perform(get("/api/auth/moi"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
        mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "Bearer jeton-invente"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/moi").header(HttpHeaders.AUTHORIZATION, "jeton-sans-prefixe"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/auth/moi").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prenom\": \"X\", \"nom\": \"Y\", \"email\": \"x@example.com\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/auth/moi/mot-de-passe").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ancienMotDePasse\": \"a\", \"nouveauMotDePasse\": \"bbbbbbbb\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void renvoieLeCompteDeLaSession() throws Exception {
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE).andExpect(status().isCreated());
        String jeton = jetonApresConnexion(EMAIL, MOT_DE_PASSE);

        mockMvc.perform(avecJeton(get("/api/auth/moi"), jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prenom").value("Léa"))
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.motDePasseHash").doesNotExist())
                .andExpect(content().string(not(containsString("$2"))));
    }

    @Test
    void laDeconnexionInvalideLeJeton() throws Exception {
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE).andExpect(status().isCreated());
        String jeton = jetonApresConnexion(EMAIL, MOT_DE_PASSE);
        mockMvc.perform(avecJeton(get("/api/auth/moi"), jeton)).andExpect(status().isOk());

        mockMvc.perform(avecJeton(post("/api/auth/deconnexion"), jeton)).andExpect(status().isNoContent());

        mockMvc.perform(avecJeton(get("/api/auth/moi"), jeton)).andExpect(status().isUnauthorized());
        // Se déconnecter deux fois, ou sans jeton, ne provoque pas d'erreur.
        mockMvc.perform(avecJeton(post("/api/auth/deconnexion"), jeton)).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/deconnexion")).andExpect(status().isNoContent());
    }

    @Test
    void modifieLeProfil() throws Exception {
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE).andExpect(status().isCreated());
        inscrire("Paul", "Martin", "paul.martin@example.com", MOT_DE_PASSE).andExpect(status().isCreated());
        String jeton = jetonApresConnexion(EMAIL, MOT_DE_PASSE);

        mockMvc.perform(avecJeton(patch("/api/auth/moi"), jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prenom\": \"Léa-Marie\", \"nom\": \"Durand\", \"email\": \"lea.durand@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prenom").value("Léa-Marie"))
                .andExpect(jsonPath("$.nom").value("Durand"))
                .andExpect(jsonPath("$.email").value("lea.durand@example.com"));
        // L'e-mail d'un autre compte est refusé, un e-mail invalide aussi.
        mockMvc.perform(avecJeton(patch("/api/auth/moi"), jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prenom\": \"Léa\", \"nom\": \"Durand\", \"email\": \"paul.martin@example.com\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(avecJeton(patch("/api/auth/moi"), jeton).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prenom\": \"Léa\", \"nom\": \"Durand\", \"email\": \"pas-un-email\"}"))
                .andExpect(status().isBadRequest());

        // La connexion se fait désormais avec le nouvel e-mail.
        connecter("lea.durand@example.com", MOT_DE_PASSE).andExpect(status().isOk());
        connecter(EMAIL, MOT_DE_PASSE).andExpect(status().isUnauthorized());
    }

    @Test
    void changeLeMotDePasseSiLAncienEstLeBon() throws Exception {
        String nouveau = "Un-nouveau-mot-de-passe-9";
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE).andExpect(status().isCreated());
        String jeton = jetonApresConnexion(EMAIL, MOT_DE_PASSE);
        String autreSession = jetonApresConnexion(EMAIL, MOT_DE_PASSE);

        changerMotDePasse(jeton, "Pas-l-ancien-mot-de-passe", nouveau)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ANCIEN_MOT_DE_PASSE_INCORRECT"));
        changerMotDePasse(jeton, MOT_DE_PASSE, "court")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MOT_DE_PASSE_INVALIDE"));
        connecter(EMAIL, MOT_DE_PASSE).andExpect(status().isOk());

        changerMotDePasse(jeton, MOT_DE_PASSE, nouveau).andExpect(status().isNoContent());

        connecter(EMAIL, nouveau).andExpect(status().isOk());
        connecter(EMAIL, MOT_DE_PASSE).andExpect(status().isUnauthorized());
        // La session qui a fait le changement reste ouverte, les autres sont fermées.
        mockMvc.perform(avecJeton(get("/api/auth/moi"), jeton)).andExpect(status().isOk());
        mockMvc.perform(avecJeton(get("/api/auth/moi"), autreSession)).andExpect(status().isUnauthorized());
    }

    @Test
    void neJournaliseNiNeRenvoieJamaisUnMotDePasse(CapturedOutput sortie) throws Exception {
        String nouveau = "Un-nouveau-mot-de-passe-9";
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE)
                .andExpect(content().string(not(containsString(MOT_DE_PASSE))));
        inscrire("Léa", "Dupont", EMAIL, MOT_DE_PASSE)
                .andExpect(status().isConflict()).andExpect(content().string(not(containsString(MOT_DE_PASSE))));
        inscrire("Léa", "Dupont", "pas-un-email", MOT_DE_PASSE)
                .andExpect(content().string(not(containsString(MOT_DE_PASSE))));
        connecter(EMAIL, "Mauvais-mot-de-passe-1")
                .andExpect(content().string(not(containsString("Mauvais-mot-de-passe-1"))));
        String jeton = jetonApresConnexion(EMAIL, MOT_DE_PASSE);
        changerMotDePasse(jeton, "Mauvais-ancien-mot-2", nouveau)
                .andExpect(content().string(not(containsString(nouveau))))
                .andExpect(content().string(not(containsString("Mauvais-ancien-mot-2"))));
        changerMotDePasse(jeton, MOT_DE_PASSE, nouveau).andExpect(status().isNoContent());

        assertThat(sortie.getAll())
                .doesNotContain(MOT_DE_PASSE)
                .doesNotContain(nouveau)
                .doesNotContain("Mauvais-mot-de-passe-1")
                .doesNotContain("Mauvais-ancien-mot-2")
                .doesNotContain(jeton);
    }

    private ResultActions inscrire(String prenom, String nom, String email, String motDePasse) throws Exception {
        return mockMvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        Map.of("prenom", prenom, "nom", nom, "email", email, "motDePasse", motDePasse))));
    }

    private ResultActions connecter(String email, String motDePasse) throws Exception {
        return mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", motDePasse))));
    }

    private ResultActions changerMotDePasse(String jeton, String ancien, String nouveau) throws Exception {
        return mockMvc.perform(avecJeton(patch("/api/auth/moi/mot-de-passe"), jeton).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("ancienMotDePasse", ancien, "nouveauMotDePasse", nouveau))));
    }

    private String jetonApresConnexion(String email, String motDePasse) throws Exception {
        String reponse = connecter(email, motDePasse).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(reponse).get("jeton").asText();
    }

    private static MockHttpServletRequestBuilder avecJeton(MockHttpServletRequestBuilder requete, String jeton) {
        return requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
    }
}
