package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US15 - Le navigateur dans les tests du SSO (SCRUM-75, SCRUM-76) : départ vers le fournisseur, retour avec le code et
 * le cookie de la demande, échange du code contre une session.
 */
final class NavigateurSso {

    /** Une demande partie vers le fournisseur : ses paramètres et le cookie posé dans le navigateur. */
    record Demande(String state, String nonce, String challenge, Cookie cookie) {
    }

    private final MockMvc mockMvc;
    private final FauxFournisseurIdentite fournisseur;

    NavigateurSso(MockMvc mockMvc, FauxFournisseurIdentite fournisseur) {
        this.mockMvc = mockMvc;
        this.fournisseur = fournisseur;
    }

    /** GET /api/auth/sso/autorisation : la redirection doit partir chez le fournisseur. */
    Demande demarrer() throws Exception {
        MvcResult reponse = mockMvc.perform(get("/api/auth/sso/autorisation")).andExpect(status().isFound()).andReturn();
        URI adresse = URI.create(reponse.getResponse().getHeader(HttpHeaders.LOCATION));
        assertThat(adresse.toString()).startsWith(fournisseur.emetteur() + "/authorize?");
        Map<String, String> parametres = parametres(adresse);
        return new Demande(parametres.get("state"), parametres.get("nonce"), parametres.get("code_challenge"),
                reponse.getResponse().getCookie(SsoController.COOKIE_ETAT));
    }

    /** GET /api/auth/sso/retour avec le code et le cookie de la demande : l'adresse où le serveur renvoie le navigateur. */
    URI retour(String code, Demande demande) throws Exception {
        var requete = get("/api/auth/sso/retour").param("code", code).param("state", demande.state());
        if (demande.cookie() != null) requete.cookie(demande.cookie());
        return URI.create(mockMvc.perform(requete).andExpect(status().isFound()).andReturn()
                .getResponse().getHeader(HttpHeaders.LOCATION));
    }

    /** Parcours complet réussi ; renvoie le jeton de la session ouverte. */
    String connecter(String sujet, String email, Consumer<Map<String, Object>> modifier) throws Exception {
        Demande demande = demarrer();
        Map<String, Object> claims = fournisseur.claims(sujet, email, demande.nonce());
        modifier.accept(claims);
        URI application = retour(fournisseur.autoriser(demande.challenge(), claims), demande);
        assertThat(application.getPath()).as("retour vers l'application : %s", application).isEqualTo("/connexion/sso");
        String reponse = mockMvc.perform(post("/api/auth/sso/echange").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"" + parametres(application).get("code") + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(reponse, "$.jeton");
    }

    /** La raison de l'échec d'une redirection vers {@code /connexion?sso=echec&raison=…}. */
    static String raisonDEchec(URI adresse) {
        assertThat(adresse.getPath()).as("retour vers l'écran de connexion : %s", adresse).isEqualTo("/connexion");
        Map<String, String> parametres = parametres(adresse);
        assertThat(parametres).containsEntry("sso", "echec");
        return parametres.get("raison");
    }

    static Map<String, String> parametres(URI adresse) {
        return UriComponentsBuilder.fromUri(adresse).build().getQueryParams().toSingleValueMap().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey,
                        entree -> URLDecoder.decode(entree.getValue(), StandardCharsets.UTF_8)));
    }
}
