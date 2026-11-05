package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.ConnexionCalendrier;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.AllocationPlaceRepository;
import fr.kaplas.parkandsee.repository.ConnexionCalendrierRepository;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.service.NotificationService;
import fr.kaplas.parkandsee.service.PaiementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SCRUM-34 - Synchronisation avec le calendrier professionnel : connexion (SCRUM-77) et événements créés et mis à
 * jour à partir des réservations (SCRUM-78). Chaque test est annulé à la fin (@Transactional).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CalendrierControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ParkingRepository parkingRepository;
    @Autowired private ZoneRepository zoneRepository;
    @Autowired private PlaceRepository placeRepository;
    @Autowired private VehiculeRepository vehiculeRepository;
    @Autowired private UtilisateurRepository utilisateurRepository;
    @Autowired private AllocationPlaceRepository allocationRepository;
    @Autowired private ConnexionCalendrierRepository connexionRepository;

    /** La confirmation par e-mail (SCRUM-23) n'est pas le sujet ici : rien n'est envoyé. */
    @MockBean private NotificationService notificationService;

    private Place placeA01;
    private Place placeA02;
    private String jetonInes;
    private String jetonNoa;

    @BeforeEach
    void preparerDonnees() throws Exception {
        Parking parking = parkingRepository.save(
                new Parking("Parking Calendrier", "3 rue du Temps, Noisy", 48.84, 2.55, new BigDecimal("2.40")));
        Zone zone = zoneRepository.save(new Zone(parking, "C", "Zone C", -1));
        placeA01 = placeRepository.save(new Place(zone, "C01", TypePlace.STANDARD, 5.0, 2.5, null));
        placeA02 = placeRepository.save(new Place(zone, "C02", TypePlace.STANDARD, 5.0, 2.5, null));
        vehiculeRepository.save(new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, null));
        jetonInes = jetonDUnNouveauCompte("Inès", "ines.calendrier@example.com");
        jetonNoa = jetonDUnNouveauCompte("Noa", "noa.calendrier@example.com");
    }

    // --- SCRUM-77 : connexion au calendrier ---

    @Test
    void sansSessionLeCalendrierEstInaccessible() throws Exception {
        mockMvc.perform(get("/api/calendrier")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/calendrier").contentType(MediaType.APPLICATION_JSON).content("{\"fournisseur\": \"GOOGLE\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/calendrier")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/calendrier/reservations/1.ics")).andExpect(status().isUnauthorized());
    }

    @Test
    void unCompteNeufNAPasDeCalendrierConnecte() throws Exception {
        mockMvc.perform(avecJeton(get("/api/calendrier"), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connecte").value(false))
                .andExpect(jsonPath("$.adresseFlux").value(nullValue()));
    }

    @Test
    void connecterDonneUneAdresseSecreteUneSeuleFois() throws Exception {
        connecter(jetonInes, "GOOGLE")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.connecte").value(true))
                .andExpect(jsonPath("$.fournisseur").value("GOOGLE"))
                .andExpect(jsonPath("$.connecteLe").isNotEmpty())
                .andExpect(jsonPath("$.adresseFlux").value(matchesPattern("/api/calendrier/flux/[A-Za-z0-9_-]{43}\\.ics")));

        // Ensuite, l'état ne redonne pas l'adresse : le jeton n'est pas conservé en clair.
        mockMvc.perform(avecJeton(get("/api/calendrier"), jetonInes))
                .andExpect(jsonPath("$.connecte").value(true))
                .andExpect(jsonPath("$.fournisseur").value("GOOGLE"))
                .andExpect(jsonPath("$.derniereSynchroLe").value(nullValue()))
                .andExpect(jsonPath("$.adresseFlux").value(nullValue()));
    }

    @Test
    void seulLeHachageDuJetonEstEnregistre() throws Exception {
        String jeton = jetonDeLAdresse(adresseFlux(jetonInes, "OUTLOOK"));

        ConnexionCalendrier connexion = connexionRepository.findAll().get(0);
        assertThat(connexion.getJetonHash()).hasSize(64).doesNotContain(jeton);
    }

    @Test
    void refuseUneConnexionSansCalendrierChoisi() throws Exception {
        connecter(jetonInes, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FOURNISSEUR_REQUIS"));
        assertThat(connexionRepository.count()).isZero();
    }

    @Test
    void reconnecterRemplaceLAncienneAdresse() throws Exception {
        String ancienne = adresseFlux(jetonInes, "GOOGLE");
        String nouvelle = adresseFlux(jetonInes, "APPLE");

        assertThat(nouvelle).isNotEqualTo(ancienne);
        mockMvc.perform(get(ancienne)).andExpect(status().isNotFound());
        mockMvc.perform(get(nouvelle)).andExpect(status().isOk());
        assertThat(connexionRepository.count()).isEqualTo(1);
    }

    @Test
    void deconnecterCoupeLAdresse() throws Exception {
        String adresse = adresseFlux(jetonInes, "GOOGLE");

        mockMvc.perform(avecJeton(delete("/api/calendrier"), jetonInes)).andExpect(status().isNoContent());

        mockMvc.perform(get(adresse))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("n'existe pas")));
        mockMvc.perform(avecJeton(get("/api/calendrier"), jetonInes)).andExpect(jsonPath("$.connecte").value(false));
    }

    @Test
    void uneAdresseInventeeNeDonneRien() throws Exception {
        mockMvc.perform(get("/api/calendrier/flux/nimporte-quoi.ics")).andExpect(status().isNotFound());
    }

    // --- SCRUM-78 : événement créé à la réservation, mis à jour quand elle change ---

    @Test
    void uneReservationApparaitDansLeCalendrierSansRessaisie() throws Exception {
        String adresse = adresseFlux(jetonInes, "GOOGLE");
        long id = idDe(reserver(jetonInes, placeA01.getId(), dans(60), 90).andExpect(status().isCreated()));

        String ics = lireFlux(adresse);

        assertThat(ics).startsWith("BEGIN:VCALENDAR\r\n").endsWith("END:VCALENDAR\r\n")
                .contains("UID:reservation-" + id + "@parkandsee.kaplas.fr")
                .contains("SUMMARY:Place C01 réservée · Parking Calendrier")
                .contains("LOCATION:Parking Calendrier\\, 3 rue du Temps\\, Noisy")
                .contains("STATUS:CONFIRMED")
                .contains("SEQUENCE:0")
                .contains("BEGIN:VALARM");
        // Le calendrier vient de lire le flux : l'utilisateur voit que la synchronisation marche.
        mockMvc.perform(avecJeton(get("/api/calendrier"), jetonInes))
                .andExpect(jsonPath("$.derniereSynchroLe").isNotEmpty());
    }

    @Test
    void uneReservationAnnuleeMetAJourLeMemeEvenement() throws Exception {
        String adresse = adresseFlux(jetonInes, "GOOGLE");
        long id = idDe(reserver(jetonInes, placeA01.getId(), dans(60), 90));

        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes)).andExpect(status().isOk());

        String ics = lireFlux(adresse);
        assertThat(ics).contains("UID:reservation-" + id + "@parkandsee.kaplas.fr")
                .contains("STATUS:CANCELLED")
                .contains("SEQUENCE:1")
                .contains("SUMMARY:Annulée · Place C01")
                .doesNotContain("BEGIN:VALARM");
        // Un seul événement pour cette réservation : il est remplacé, pas doublé.
        assertThat(ics.split("BEGIN:VEVENT", -1)).hasSize(2);
    }

    @Test
    void leFluxNeMontreQueLesReservationsDuCompte() throws Exception {
        String adresseInes = adresseFlux(jetonInes, "GOOGLE");
        long idNoa = idDe(reserver(jetonNoa, placeA02.getId(), dans(60), 60));

        assertThat(lireFlux(adresseInes)).doesNotContain("reservation-" + idNoa + "@").doesNotContain("BEGIN:VEVENT");
    }

    @Test
    void lesPlacesAttribueesALEmployeApparaissentAussi() throws Exception {
        Utilisateur ines = utilisateurRepository.findByEmailIgnoreCase("ines.calendrier@example.com").orElseThrow();
        Utilisateur gestionnaire = utilisateurRepository.save(
                new Utilisateur("Roux", "Nathalie", "nathalie.calendrier@example.com", "x", Role.GESTIONNAIRE));
        LocalDateTime demain = LocalDateTime.now().plusDays(1).truncatedTo(ChronoUnit.HOURS);
        AllocationPlace allocation = allocationRepository.save(
                new AllocationPlace(placeA02, ines, gestionnaire, demain, demain.plusHours(8), LocalDateTime.now()));
        String adresse = adresseFlux(jetonInes, "OUTLOOK");

        assertThat(lireFlux(adresse)).contains("UID:allocation-" + allocation.getId() + "@parkandsee.kaplas.fr")
                .contains("SUMMARY:Place C02 attribuée · Parking Calendrier")
                .contains("STATUS:CONFIRMED");

        allocation.revoquer(LocalDateTime.now());
        assertThat(lireFlux(adresse)).contains("STATUS:CANCELLED").contains("SUMMARY:Retirée · Place C02");
    }

    @Test
    void uneReservationSeTelechargeEnFichierIcs() throws Exception {
        long id = idDe(reserver(jetonInes, placeA01.getId(), dans(60), 90));

        mockMvc.perform(avecJeton(get("/api/calendrier/reservations/{id}.ics", id), jetonInes))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/calendar"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("reservation-" + id + ".ics")))
                .andExpect(content().string(containsString("UID:reservation-" + id + "@parkandsee.kaplas.fr")));

        // La réservation d'un autre compte reste introuvable.
        mockMvc.perform(avecJeton(get("/api/calendrier/reservations/{id}.ics", id), jetonNoa))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_INCONNUE"));
    }

    // --- outils ---

    private ResultActions connecter(String jeton, String fournisseur) throws Exception {
        String corps = fournisseur == null ? "{}" : "{\"fournisseur\": \"" + fournisseur + "\"}";
        return mockMvc.perform(avecJeton(post("/api/calendrier"), jeton).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private String adresseFlux(String jeton, String fournisseur) throws Exception {
        String reponse = connecter(jeton, fournisseur).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(reponse, "$.adresseFlux");
    }

    private static String jetonDeLAdresse(String adresse) {
        return adresse.substring("/api/calendrier/flux/".length(), adresse.length() - ".ics".length());
    }

    private String lireFlux(String adresse) throws Exception {
        return mockMvc.perform(get(adresse))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/calendar"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)
                // Les lignes longues sont pliées (RFC 5545) : on les déplie pour chercher dedans.
                .replace("\r\n ", "");
    }

    private ResultActions reserver(String jeton, Long placeId, LocalDateTime debut, int dureeMinutes) throws Exception {
        return mockMvc.perform(avecJeton(post("/api/reservations"), jeton).contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeId\": " + placeId + ", \"debut\": \"" + debut + "\", \"dureeMinutes\": " + dureeMinutes + ", \"moyen\": \"CB\", \"numeroCarte\": \"4242 4242 4242 4242\"}"));
    }

    private static long idDe(ResultActions reponse) throws Exception {
        return ((Number) JsonPath.read(reponse.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private static LocalDateTime dans(int minutes) {
        return LocalDateTime.now().plusMinutes(minutes).truncatedTo(ChronoUnit.MINUTES);
    }

    private static MockHttpServletRequestBuilder avecJeton(MockHttpServletRequestBuilder requete, String jeton) {
        return requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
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
