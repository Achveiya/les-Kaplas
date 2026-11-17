package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.*;
import fr.kaplas.parkandsee.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Le conducteur retrouve et paie ses amendes en ligne ; une amende payée ne se paie pas deux fois. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AmendeControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ParkingRepository parkingRepository;
    @Autowired private ZoneRepository zoneRepository;
    @Autowired private UtilisateurRepository utilisateurRepository;
    @Autowired private VehiculeRepository vehiculeRepository;
    @Autowired private InfractionRepository infractionRepository;

    private String jetonInes;
    private String jetonNoa;
    private Infraction amende;

    @BeforeEach
    void preparer() throws Exception {
        Zone zone = zoneRepository.save(new Zone(
                parkingRepository.save(new Parking("Parking Amendes", "1 rue A", 48.8, 2.5, new BigDecimal("2.00"))), "A", "Zone A", 0));
        jetonInes = inscrire("ines.amende@example.com");
        jetonNoa = inscrire("noa.amende@example.com");
        Utilisateur ines = utilisateurRepository.findByEmailIgnoreCase("ines.amende@example.com").orElseThrow();
        Utilisateur agent = utilisateurRepository.save(new Utilisateur("D", "Sami", "agent.amende@example.com", "x", Role.AGENT));
        Vehicule voiture = vehiculeRepository.save(new Vehicule("QR-111-ST", TypeVehicule.VOITURE, ines));
        amende = new Infraction("QR-111-ST", voiture, zone, null, null, agent, MotifInfraction.STATIONNEMENT_EXPIRE,
                LocalDateTime.now().minusHours(3));
        amende.setMontant(new BigDecimal("35.00"));
        amende = infractionRepository.save(amende);
    }

    @Test
    void leConducteurVoitLAmendeDeSonVehiculeEtLaPaie() throws Exception {
        mockMvc.perform(get("/api/amendes").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].statut").value("EMISE"))
                .andExpect(jsonPath("$[0].montant").value(35.00));

        payer(jetonInes, "4242 4242 4242 4242")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("PAYEE"))
                .andExpect(jsonPath("$.payeLe").isNotEmpty());
        assertThat(infractionRepository.findById(amende.getId()).orElseThrow().getReferencePaiement()).startsWith("SIMU-");

        // Une amende payée ne se paie pas une deuxième fois.
        payer(jetonInes, "4242 4242 4242 4242")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AMENDE_DEJA_PAYEE"));
    }

    @Test
    void cEstLAmendeDemandeeQuiEstPayee() throws Exception {
        Infraction autre = new Infraction("QR-111-ST", amende.getVehicule(), amende.getZone(), null, null, amende.getAgent(),
                MotifInfraction.STATIONNEMENT_GENANT, LocalDateTime.now().minusHours(1));
        autre.setMontant(new BigDecimal("35.00"));
        autre = infractionRepository.save(autre);

        mockMvc.perform(post("/api/amendes/{id}/paiement", autre.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonInes)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"moyen\": \"CB\", \"numeroCarte\": \"4242 4242 4242 4242\"}"))
                .andExpect(status().isOk());
        assertThat(infractionRepository.findById(autre.getId()).orElseThrow().getStatut()).isEqualTo(StatutInfraction.PAYEE);
        assertThat(infractionRepository.findById(amende.getId()).orElseThrow().getStatut()).isEqualTo(StatutInfraction.EMISE);
    }

    @Test
    void uneCarteRefuseeNeChangeRien() throws Exception {
        payer(jetonInes, "4000 0000 0000 0002")
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PAIEMENT_REFUSE"));
        assertThat(infractionRepository.findById(amende.getId()).orElseThrow().getStatut()).isEqualTo(StatutInfraction.EMISE);
    }

    @Test
    void unAutreConducteurNeVoitNiNePaieLAmende() throws Exception {
        mockMvc.perform(get("/api/amendes").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonNoa))
                .andExpect(jsonPath("$", hasSize(0)));
        payer(jetonNoa, "4242 4242 4242 4242").andExpect(status().isNotFound());
        mockMvc.perform(get("/api/amendes")).andExpect(status().isUnauthorized());
    }

    @Test
    void uneAmendeAnnuleeNeSePaiePas() throws Exception {
        amende.setStatut(StatutInfraction.ANNULEE);
        payer(jetonInes, "4242 4242 4242 4242")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("AMENDE_NON_PAYABLE"));
    }

    private ResultActions payer(String jeton, String carte) throws Exception {
        return mockMvc.perform(post("/api/amendes/{id}/paiement", amende.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton).contentType(MediaType.APPLICATION_JSON)
                .content("{\"moyen\": \"CB\", \"numeroCarte\": \"" + carte + "\"}"));
    }

    private String inscrire(String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prenom\": \"T\", \"nom\": \"Test\", \"email\": \"" + email + "\", \"motDePasse\": \"un-mot-de-passe\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(reponse, "$.jeton");
    }
}
