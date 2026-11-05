package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.AllocationPlaceRepository;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.service.NotificationAllocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SCRUM-26 - Notification de l'employé à l'allocation et à la révocation (SCRUM-65). Le service d'envoi est remplacé
 * par un faux : on vérifie qu'il est appelé au bon moment, et qu'un échec d'envoi ne bloque jamais l'allocation ni
 * la révocation. Le contenu des messages est testé dans {@code NotificationAllocationTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AllocationNotificationTest {

    private static final String MOT_DE_PASSE = "un-mot-de-passe";

    @MockitoBean
    private NotificationAllocation notification;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ParkingRepository parkingRepository;

    @Autowired
    private ZoneRepository zoneRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private AllocationPlaceRepository allocationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Place place;
    private Utilisateur agent;
    private Utilisateur conducteur;
    private String jeton;

    @BeforeEach
    void preparerDonnees() throws Exception {
        Parking parking = parkingRepository.save(
                new Parking("Parking Notification", "1 rue N", 48.84, 2.55, new BigDecimal("2.00")));
        Zone zone = zoneRepository.save(new Zone(parking, "A", "Zone A", 0));
        place = placeRepository.save(new Place(zone, "A01", TypePlace.STANDARD, 5.0, 2.5, null));
        compte("Roux", "Nathalie", "nathalie.notif@example.com", Role.GESTIONNAIRE);
        agent = compte("Durand", "Sami", "sami.notif@example.com", Role.AGENT);
        conducteur = compte("Martin", "Camille", "camille.notif@example.com", Role.CONDUCTEUR);
        jeton = connecter("nathalie.notif@example.com");
    }

    @Test
    void previentLEmployeQuandUnePlaceLuiEstAllouee() throws Exception {
        allouer(agent.getId())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.notifieeLe").isNotEmpty());

        ArgumentCaptor<AllocationPlace> allocation = ArgumentCaptor.forClass(AllocationPlace.class);
        verify(notification).attribution(allocation.capture());
        assertThat(allocation.getValue().getEmploye().getEmail()).isEqualTo("sami.notif@example.com");
        assertThat(allocation.getValue().getPlace().getNumero()).isEqualTo("A01");
    }

    @Test
    void uneNotificationEnEchecNeBloquePasLAllocation() throws Exception {
        doThrow(new IllegalStateException("Serveur d'e-mail injoignable")).when(notification).attribution(any());

        allouer(agent.getId())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("A_VENIR"))
                // L'employé n'a pas été prévenu : le gestionnaire le voit.
                .andExpect(jsonPath("$.notifieeLe").value(nullValue()));

        assertThat(allocationRepository.count()).isEqualTo(1);
        assertThat(allocationRepository.findAll().get(0).getNotifieeLe()).isNull();
    }

    @Test
    void neNotifiePasQuandLAllocationEstRefusee() throws Exception {
        allouer(conducteur.getId()).andExpect(status().isBadRequest());

        verifyNoInteractions(notification);
        assertThat(allocationRepository.count()).isZero();
    }

    @Test
    void previentLEmployeQuandSonAllocationEstRevoquee() throws Exception {
        Long allocationId = idDe(allouer(agent.getId()).andExpect(status().isCreated()));

        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", allocationId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REVOQUEE"));

        ArgumentCaptor<AllocationPlace> allocation = ArgumentCaptor.forClass(AllocationPlace.class);
        verify(notification).revocation(allocation.capture());
        assertThat(allocation.getValue().getEmploye().getEmail()).isEqualTo("sami.notif@example.com");
    }

    @Test
    void uneRevocationEstFaiteMemeSiLaNotificationEchoue() throws Exception {
        Long allocationId = idDe(allouer(agent.getId()).andExpect(status().isCreated()));
        doThrow(new IllegalStateException("Serveur d'e-mail injoignable")).when(notification).revocation(any());

        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", allocationId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REVOQUEE"));

        mockMvc.perform(avecJeton(get("/api/allocations/{id}", allocationId)))
                .andExpect(jsonPath("$.statut").value("REVOQUEE"));
    }

    @Test
    void neNotifiePasQuandLaRevocationEstRefusee() throws Exception {
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        AllocationPlace terminee = allocationRepository.save(new AllocationPlace(place, agent,
                utilisateurRepository.findByEmailIgnoreCase("nathalie.notif@example.com").orElseThrow(),
                maintenant.minusDays(10), maintenant.minusDays(2), maintenant.minusDays(11)));

        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", terminee.getId())))
                .andExpect(status().isConflict());

        verifyNoInteractions(notification);
    }

    // ---- Outils ----

    private ResultActions allouer(Long employeId) throws Exception {
        LocalDateTime debut = LocalDateTime.now().plusHours(1).truncatedTo(ChronoUnit.MINUTES);
        return mockMvc.perform(avecJeton(post("/api/allocations"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeId\": " + place.getId() + ", \"employeId\": " + employeId + ", \"debut\": \"" + debut
                        + "\", \"fin\": \"" + debut.plusDays(2) + "\"}"));
    }

    private MockHttpServletRequestBuilder avecJeton(MockHttpServletRequestBuilder requete) {
        return requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
    }

    private static Long idDe(ResultActions reponse) throws Exception {
        String contenu = reponse.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(contenu, "$.id")).longValue();
    }

    private Utilisateur compte(String nom, String prenom, String email, Role role) {
        return utilisateurRepository.save(new Utilisateur(nom, prenom, email, passwordEncoder.encode(MOT_DE_PASSE), role));
    }

    private String connecter(String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"" + email + "\", \"motDePasse\": \"" + MOT_DE_PASSE + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.jeton");
    }
}
