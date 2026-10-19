package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutReservation;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReservationRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.service.NotificationService;
import fr.kaplas.parkandsee.service.PaiementService;
import fr.kaplas.parkandsee.service.ReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class ReservationControllerTest {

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
    private VehiculeRepository vehiculeRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private StationnementRepository stationnementRepository;

    @MockBean
    private NotificationService notificationService;

    private Parking parking;
    private Zone zone;
    private Place placeLibre;
    private Place autrePlaceLibre;
    private Place placeOccupee;
    private Vehicule vehicule;
    private String jetonInes;
    private String jetonNoa;

    @BeforeEach
    void preparerDonnees() throws Exception {
        parking = parkingRepository.save(
                new Parking("Parking Réservation", "1 rue R", 48.84, 2.55, new BigDecimal("2.40")));
        zone = zoneRepository.save(new Zone(parking, "A", "Zone A", 0));
        placeLibre = placeRepository.save(new Place(zone, "A01", TypePlace.STANDARD, 5.0, 2.5, null));
        autrePlaceLibre = placeRepository.save(new Place(zone, "A02", TypePlace.STANDARD, 5.0, 2.5, null));
        placeOccupee = new Place(zone, "A03", TypePlace.STANDARD, 5.0, 2.5, null);
        placeOccupee.setStatut(StatutPlace.OCCUPEE);
        placeRepository.save(placeOccupee);
        vehicule = vehiculeRepository.save(new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, null));

        jetonInes = jetonDUnNouveauCompte("Inès", "ines.reservation@example.com");
        jetonNoa = jetonDUnNouveauCompte("Noa", "noa.reservation@example.com");
    }

    @Test
    void reserveUnePlaceLibreEtRenvoieLaConfirmation() throws Exception {
        LocalDateTime debut = dans(60);

        reserver(jetonInes, placeLibre.getId(), debut, 90)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.reference").value(matchesPattern("RES-[A-Z2-9]{8}")))
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"))
                .andExpect(jsonPath("$.debut").value(containsString(debut.toString())))
                .andExpect(jsonPath("$.fin").value(containsString(debut.plusMinutes(90).toString())))
                .andExpect(jsonPath("$.limitePresentation").value(containsString(
                        debut.plusMinutes(ReservationService.DELAI_PRESENTATION_MINUTES).toString())))
                .andExpect(jsonPath("$.place").value("A01"))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.parking").value("Parking Réservation"))
                .andExpect(jsonPath("$.montantEstime").value(3.60))
                .andExpect(jsonPath("$.stationnementId").value(nullValue()));

        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.RESERVEE);
        Reservation reservation = reservationRepository.findAll().get(0);
        assertThat(reservation.getStatut()).isEqualTo(StatutReservation.CONFIRMEE);
        assertThat(reservation.getUtilisateur().getEmail()).isEqualTo("ines.reservation@example.com");
    }

    @Test
    void unePlaceReserveeNEstPlusProposeeAuxAutresConducteurs() throws Exception {
        mockMvc.perform(get("/api/parkings/{id}", parking.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(2));
        reserver(jetonInes, placeLibre.getId(), dans(30), 60).andExpect(status().isCreated());

        mockMvc.perform(get("/api/parkings/{id}", parking.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(1));
        mockMvc.perform(get("/api/parkings/{id}/zones", parking.getId())).andExpect(jsonPath("$[0].nbPlacesLibres").value(1));
        mockMvc.perform(get("/api/zones/{id}/places", zone.getId()).param("statut", "LIBRE"))
                .andExpect(jsonPath("$[*].numero").value(contains("A02")));
        mockMvc.perform(get("/api/zones/{id}/places", zone.getId()))
                .andExpect(jsonPath("$[?(@.numero == 'A01')].statut").value(contains("RESERVEE")));

        reserver(jetonNoa, placeLibre.getId(), dans(30), 60)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_INDISPONIBLE"));
        payer(jetonNoa, placeLibre.getId()).andExpect(status().isConflict());
        payer(null, placeLibre.getId()).andExpect(status().isConflict());
        assertThat(stationnementRepository.count()).isZero();
        assertThat(reservationRepository.count()).isEqualTo(1);
    }

    @Test
    void refuseUnePlaceDejaPrise() throws Exception {
        reserver(jetonInes, placeOccupee.getId(), dans(30), 60)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_INDISPONIBLE"))
                .andExpect(jsonPath("$.message").value(containsString("plus disponible")));

        assertThat(reservationRepository.count()).isZero();
        assertThat(placeRepository.findById(placeOccupee.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.OCCUPEE);
    }

    @Test
    void refuseUnCreneauInvalideSansRienReserver() throws Exception {
        String[] corps = {
                corps(placeLibre.getId(), dans(-30).toString(), 60),
                corps(placeLibre.getId(), dans(60 * ReservationService.AVANCE_MAX_HEURES + 60).toString(), 60),
                corps(placeLibre.getId(), dans(30).toString(), 10),
                corps(placeLibre.getId(), dans(30).toString(), 25 * 60),
                corps(placeLibre.getId(), "13/10/2026 18:30", 60),
                "{\"placeId\": " + placeLibre.getId() + ", \"dureeMinutes\": 60}",
                "{\"placeId\": " + placeLibre.getId() + ", \"debut\": \"" + dans(30) + "\"}"
        };
        for (String requete : corps) {
            mockMvc.perform(avecJeton(post("/api/reservations"), jetonInes)
                            .contentType(MediaType.APPLICATION_JSON).content(requete))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("CRENEAU_INVALIDE"))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        assertThat(reservationRepository.count()).isZero();
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void refuseUnePlaceInconnueOuAbsente() throws Exception {
        reserver(jetonInes, 999_999L, dans(30), 60)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_INCONNUE"));
        mockMvc.perform(avecJeton(post("/api/reservations"), jetonInes).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"debut\": \"" + dans(30) + "\", \"dureeMinutes\": 60}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLACE_REQUISE"));
    }

    @Test
    void exigeUneSessionPourToutesLesRoutes() throws Exception {
        String requete = corps(placeLibre.getId(), dans(30).toString(), 60);
        mockMvc.perform(post("/api/reservations").contentType(MediaType.APPLICATION_JSON).content(requete))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
        mockMvc.perform(avecJeton(post("/api/reservations"), "jeton-inconnu")
                        .contentType(MediaType.APPLICATION_JSON).content(requete))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservations/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/reservations/1")).andExpect(status().isUnauthorized());

        assertThat(reservationRepository.count()).isZero();
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void refuseLaReservationAUnCompteAgent() throws Exception {
        Utilisateur agent = utilisateurRepository.findByEmailIgnoreCase("noa.reservation@example.com").orElseThrow();
        agent.setRole(Role.AGENT);
        utilisateurRepository.save(agent);

        reserver(jetonNoa, placeLibre.getId(), dans(30), 60)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RESERVE_AUX_CONDUCTEURS"))
                .andExpect(jsonPath("$.message").value(containsString("conducteur")));

        assertThat(reservationRepository.count()).isZero();
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void unConducteurNAQuUneReservationEnCours() throws Exception {
        reserver(jetonInes, placeLibre.getId(), dans(30), 60).andExpect(status().isCreated());

        reserver(jetonInes, autrePlaceLibre.getId(), dans(120), 60)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_EN_COURS"));
        assertThat(placeRepository.findById(autrePlaceLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void unConducteurNeVoitQueSesReservations() throws Exception {
        Long idInes = idDe(reserver(jetonInes, placeLibre.getId(), dans(30), 60));
        Long idNoa = idDe(reserver(jetonNoa, autrePlaceLibre.getId(), dans(45), 60));

        mockMvc.perform(avecJeton(get("/api/reservations"), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(idInes))
                .andExpect(jsonPath("$[0].place").value("A01"));
        mockMvc.perform(avecJeton(get("/api/reservations/{id}", idInes), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"));

        mockMvc.perform(avecJeton(get("/api/reservations/{id}", idNoa), jetonInes))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_INCONNUE"));
        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", idNoa), jetonInes))
                .andExpect(status().isNotFound());
        assertThat(reservationRepository.findById(idNoa).orElseThrow().getStatut()).isEqualTo(StatutReservation.CONFIRMEE);
    }

    @Test
    void lAnnulationLibereLaPlace() throws Exception {
        Long id = idDe(reserver(jetonInes, placeLibre.getId(), dans(30), 60));

        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"));
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
        mockMvc.perform(get("/api/parkings/{id}", parking.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(2));

        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_CLOTUREE"));
        reserver(jetonNoa, placeLibre.getId(), dans(30), 60).andExpect(status().isCreated());
        reserver(jetonInes, autrePlaceLibre.getId(), dans(30), 60).andExpect(status().isCreated());
    }

    @Test
    void leConducteurQuiAReserveSePresenteEnPayantSaPlace() throws Exception {
        Long id = idDe(reserver(jetonInes, placeLibre.getId(), dans(0), 60));

        payer(jetonInes, placeLibre.getId())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.place").value("A01"));

        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.OCCUPEE);
        mockMvc.perform(avecJeton(get("/api/reservations/{id}", id), jetonInes))
                .andExpect(jsonPath("$.statut").value("HONOREE"))
                .andExpect(jsonPath("$.stationnementId").isNumber());

        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_CLOTUREE"));
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.OCCUPEE);
    }

    @Test
    void uneReservationDontLaLimiteEstPasseeEstExpiree() throws Exception {
        Long id = reservationEchue(placeLibre, "ines.reservation@example.com").getId();

        mockMvc.perform(avecJeton(get("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EXPIREE"));

        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_CLOTUREE"));
        payer(jetonInes, placeLibre.getId()).andExpect(status().isConflict());

        reserver(jetonInes, autrePlaceLibre.getId(), dans(30), 60).andExpect(status().isCreated());
    }

    @Test
    void notificationDeclencheeALaReservationEtEchecNEmpechePasLaReservation() throws Exception {
        // Given : Le service de notification lève une exception lors de l'envoi
        doThrow(new RuntimeException("Serveur e-mail indisponible"))
                .when(notificationService)
                .envoyerConfirmationReservation(any());

        LocalDateTime debut = dans(60);

        // When & Then : La réservation réussit quand même (201 CREATED)
        reserver(jetonInes, placeLibre.getId(), debut, 90)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"))
                .andExpect(jsonPath("$.reference").exists());

        // Vérification : L'envoi de la notification a bien été tenté
        verify(notificationService).envoyerConfirmationReservation(any());
}
    private Reservation reservationEchue(Place place, String email) {
        Utilisateur utilisateur = utilisateurRepository.findByEmailIgnoreCase(email).orElseThrow();
        LocalDateTime debut = dans(-60);
        place.setStatut(StatutPlace.RESERVEE);
        placeRepository.save(place);
        return reservationRepository.save(new Reservation("RES-ECHUE234", place, utilisateur, vehicule, debut,
                debut.plusMinutes(60), debut.plusMinutes(ReservationService.DELAI_PRESENTATION_MINUTES),
                debut.minusMinutes(30)));
    }

    private static LocalDateTime dans(int minutes) {
        return LocalDateTime.now().plusMinutes(minutes).truncatedTo(ChronoUnit.MINUTES);
    }

    private static String corps(Long placeId, String debut, int dureeMinutes) {
        return "{\"placeId\": " + placeId + ", \"debut\": \"" + debut + "\", \"dureeMinutes\": " + dureeMinutes + "}";
    }

    private ResultActions reserver(String jeton, Long placeId, LocalDateTime debut, int dureeMinutes) throws Exception {
        return mockMvc.perform(avecJeton(post("/api/reservations"), jeton)
                .contentType(MediaType.APPLICATION_JSON).content(corps(placeId, debut.toString(), dureeMinutes)));
    }

    private ResultActions payer(String jeton, Long placeId) throws Exception {
        MockHttpServletRequestBuilder requete = post("/api/paiements").contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeId\": " + placeId + ", \"dureeMinutes\": 60, \"moyen\": \"CB\","
                        + " \"numeroCarte\": \"4242 4242 4242 4242\"}");
        return mockMvc.perform(jeton == null ? requete : avecJeton(requete, jeton));
    }

    private static MockHttpServletRequestBuilder avecJeton(MockHttpServletRequestBuilder requete, String jeton) {
        return requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
    }

    private static Long idDe(ResultActions reponse) throws Exception {
        String corps = reponse.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corps, "$.id")).longValue();
    }

    private String jetonDUnNouveauCompte(String prenom, String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prenom\": \"" + prenom + "\", \"nom\": \"Test\", \"email\": \"" + email
                                + "\", \"motDePasse\": \"un-mot-de-passe\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(reponse, "$.jeton");
    }
}