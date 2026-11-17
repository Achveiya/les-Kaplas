package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.RegleAccesRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US14 - Administration des règles d'accès par zone (SCRUM-72) : réservée aux gestionnaires. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RegleAccesControllerTest {

    private static final String MOT_DE_PASSE = "un-mot-de-passe";

    @Autowired private MockMvc mockMvc;
    @Autowired private ParkingRepository parkingRepository;
    @Autowired private ZoneRepository zoneRepository;
    @Autowired private UtilisateurRepository utilisateurRepository;
    @Autowired private RegleAccesRepository regleAccesRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private Zone zoneA;
    private Zone zoneB;
    private String jetonGestionnaire;
    private String jetonConducteur;

    @BeforeEach
    void preparerDonnees() throws Exception {
        Parking parking = parkingRepository.save(new Parking("Parking Règles", "1 rue R", 48.84, 2.55, new BigDecimal("2.00")));
        zoneA = zoneRepository.save(new Zone(parking, "A", "Zone A", 0));
        zoneB = zoneRepository.save(new Zone(parking, "B", "Zone B", 0));
        compte("gestion.regles@example.com", Role.GESTIONNAIRE);
        compte("conducteur.regles@example.com", Role.CONDUCTEUR);
        jetonGestionnaire = connecter("gestion.regles@example.com");
        jetonConducteur = connecter("conducteur.regles@example.com");
    }

    @Test
    void leGestionnaireCreeListeEtDesactiveUneRegle() throws Exception {
        String reponse = creer(jetonGestionnaire, zoneA.getId(),
                "{\"typeVehiculeAutorise\": \"MOTO\", \"heureDebut\": \"22:00:00\", \"heureFin\": \"06:00:00\","
                        + " \"listeBlanche\": [\"AB-123-CD\"]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.zoneId").value(zoneA.getId()))
                .andExpect(jsonPath("$.typeVehiculeAutorise").value("MOTO"))
                .andExpect(jsonPath("$.listeBlanche", contains("AB-123-CD")))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(reponse, "$.id")).longValue();

        mockMvc.perform(avecJeton(get("/api/zones/" + zoneA.getId() + "/regles"), jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(avecJeton(delete("/api/zones/" + zoneA.getId() + "/regles/" + id), jetonGestionnaire))
                .andExpect(status().isNoContent());
        assertThat(regleAccesRepository.findById(id).orElseThrow().isActive()).isFalse();
        mockMvc.perform(avecJeton(get("/api/zones/" + zoneA.getId() + "/regles"), jetonGestionnaire))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void sansSessionLesReglesSontInaccessibles() throws Exception {
        mockMvc.perform(get("/api/zones/" + zoneA.getId() + "/regles")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/zones/" + zoneA.getId() + "/regles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"typeVehiculeAutorise\": \"MOTO\"}")).andExpect(status().isUnauthorized());
        assertThat(regleAccesRepository.count()).isZero();
    }

    @Test
    void unConducteurNePeutNiCreerNiDesactiverUneRegle() throws Exception {
        creer(jetonConducteur, zoneA.getId(), "{\"typeVehiculeAutorise\": \"MOTO\"}").andExpect(status().isForbidden());
        assertThat(regleAccesRepository.count()).isZero();

        long id = idCree(zoneA.getId());
        mockMvc.perform(avecJeton(delete("/api/zones/" + zoneA.getId() + "/regles/" + id), jetonConducteur))
                .andExpect(status().isForbidden());
        assertThat(regleAccesRepository.findById(id).orElseThrow().isActive()).isTrue();
    }

    @Test
    void uneRegleNeSeDesactivePasDepuisUneAutreZone() throws Exception {
        long id = idCree(zoneA.getId());

        mockMvc.perform(avecJeton(delete("/api/zones/" + zoneB.getId() + "/regles/" + id), jetonGestionnaire))
                .andExpect(status().isNotFound());
        assertThat(regleAccesRepository.findById(id).orElseThrow().isActive()).isTrue();
    }

    @Test
    void refuseUneRegleVideOuUneZoneInconnue() throws Exception {
        creer(jetonGestionnaire, zoneA.getId(), "{\"listeBlanche\": []}").andExpect(status().isBadRequest());
        creer(jetonGestionnaire, 999_999L, "{\"typeVehiculeAutorise\": \"MOTO\"}").andExpect(status().isNotFound());
        assertThat(regleAccesRepository.count()).isZero();
    }

    @Test
    void lHistoriqueTraceQuiAFaitQuoiEtQuand() throws Exception {
        long id = idCree(zoneA.getId());
        mockMvc.perform(avecJeton(delete("/api/zones/" + zoneA.getId() + "/regles/" + id), jetonGestionnaire))
                .andExpect(status().isNoContent());

        mockMvc.perform(avecJeton(get("/api/zones/" + zoneA.getId() + "/regles/historique"), jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                // Du plus récent au plus ancien, avec l'auteur et la date du serveur.
                .andExpect(jsonPath("$[0].action").value("DESACTIVATION"))
                .andExpect(jsonPath("$[1].action").value("CREATION"))
                .andExpect(jsonPath("$[1].description").value(org.hamcrest.Matchers.containsString("réservé MOTO")))
                .andExpect(jsonPath("$[0].auteur").value("Règles T."))
                .andExpect(jsonPath("$[0].faitLe").isNotEmpty());
        // L'historique d'une autre zone reste vide.
        mockMvc.perform(avecJeton(get("/api/zones/" + zoneB.getId() + "/regles/historique"), jetonGestionnaire))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void lHistoriqueEstReserveAuGestionnaire() throws Exception {
        mockMvc.perform(avecJeton(get("/api/zones/" + zoneA.getId() + "/regles/historique"), jetonConducteur))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/zones/" + zoneA.getId() + "/regles/historique")).andExpect(status().isUnauthorized());
    }

    private long idCree(Long zoneId) throws Exception {
        String reponse = creer(jetonGestionnaire, zoneId, "{\"typeVehiculeAutorise\": \"MOTO\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(reponse, "$.id")).longValue();
    }

    private ResultActions creer(String jeton, Long zoneId, String corps) throws Exception {
        return mockMvc.perform(avecJeton(post("/api/zones/" + zoneId + "/regles"), jeton)
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private static MockHttpServletRequestBuilder avecJeton(MockHttpServletRequestBuilder requete, String jeton) {
        return requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
    }

    private void compte(String email, Role role) {
        utilisateurRepository.save(new Utilisateur("Test", "Règles", email, passwordEncoder.encode(MOT_DE_PASSE), role));
    }

    private String connecter(String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"" + email + "\", \"motDePasse\": \"" + MOT_DE_PASSE + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.jeton");
    }
}
