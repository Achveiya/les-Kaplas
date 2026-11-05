package fr.kaplas.parkandsee.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US15 - Sans configuration SSO (le cas par défaut, SCRUM-75) : le bouton du compte professionnel n'est pas proposé, et
 * une adresse du SSO ouverte quand même renvoie à l'écran de connexion classique.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SsoInactifTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void leSsoNEstPasProposeSansConfiguration() throws Exception {
        mockMvc.perform(get("/api/auth/sso/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false))
                .andExpect(jsonPath("$.libelle").doesNotExist());
    }

    @Test
    void lesAdressesDuSsoRenvoientALaConnexionClassique() throws Exception {
        for (String route : new String[] {"/api/auth/sso/autorisation", "/api/auth/sso/retour?code=x&state=y"}) {
            URI adresse = URI.create(mockMvc.perform(get(route))
                    .andExpect(status().isFound())
                    .andReturn().getResponse().getHeader(HttpHeaders.LOCATION));
            assertThat(NavigateurSso.raisonDEchec(adresse)).as(route).isEqualTo("SSO_INACTIF");
        }
    }
}
