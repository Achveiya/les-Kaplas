package fr.kaplas.parkandsee.acceptation;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.*;
import fr.kaplas.parkandsee.repository.*;
import fr.kaplas.parkandsee.service.PaiementService;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/**
 * Étapes des tests d'acceptation. Chaque scénario crée ses propres données (parking, place, conducteur) : les
 * scénarios ne dépendent pas les uns des autres. Les requêtes passent par la vraie API (MockMvc), pas par les services.
 */
@CucumberContextConfiguration
@SpringBootTest
@AutoConfigureMockMvc
public class Etapes {

    @Autowired private MockMvc mockMvc;
    @Autowired private ParkingRepository parkingRepository;
    @Autowired private ZoneRepository zoneRepository;
    @Autowired private PlaceRepository placeRepository;
    @Autowired private VehiculeRepository vehiculeRepository;
    @Autowired private UtilisateurRepository utilisateurRepository;
    @Autowired private InfractionRepository infractionRepository;
    @Autowired private AllocationPlaceRepository allocationRepository;

    private Place place;
    private String email;
    private String jeton;
    private MockHttpServletResponse reponse;
    private Long reservationId;
    private Long amendeId;
    private String adresseCalendrier;

    @Before
    public void vehiculeDeTest() {
        if (vehiculeRepository.findByImmatriculation(PaiementService.IMMATRICULATION_TEST).isEmpty()) {
            vehiculeRepository.save(new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, null));
        }
    }

    // ---------- Contexte ----------

    @Given("un parking avec une place libre au tarif de 2,40 € de l'heure")
    public void unParking() {
        String code = UUID.randomUUID().toString().substring(0, 6);
        Parking parking = parkingRepository.save(new Parking("Parking " + code, "1 rue " + code, 48.8, 2.5, new BigDecimal("2.40")));
        Zone zone = zoneRepository.save(new Zone(parking, "A", "Zone A", 0));
        place = placeRepository.save(new Place(zone, "A01", TypePlace.STANDARD, 5.0, 2.5, null));
    }

    @Given("un conducteur connecté")
    public void unConducteur() throws Exception {
        email = "conducteur-" + UUID.randomUUID() + "@example.com";
        jeton = JsonPath.read(appeler(post("/api/auth/inscription"), "{\"prenom\": \"Test\", \"nom\": \"Acceptation\", \"email\": \""
                + email + "\", \"motDePasse\": \"un-mot-de-passe\"}").getContentAsString(StandardCharsets.UTF_8), "$.jeton");
    }

    // ---------- Réservation ----------

    @When("il réserve la place dans {int} heures pour {int} minutes avec la carte {string}")
    public void ilReserve(int heures, int minutes, String carte) throws Exception {
        reserver(dans(heures * 60), minutes, carte);
    }

    @Given("il a réservé la place dans {int} heures pour {int} minutes")
    public void ilAReserveHeures(int heures, int minutes) throws Exception {
        reserver(dans(heures * 60), minutes, "4242 4242 4242 4242");
        assertThat(reponse.getStatus()).isEqualTo(201);
    }

    @Given("il a réservé la place dans {int} minutes pour {int} minutes")
    public void ilAReserveMinutes(int dans, int minutes) throws Exception {
        reserver(dans(dans), minutes, "4242 4242 4242 4242");
        assertThat(reponse.getStatus()).isEqualTo(201);
    }

    @Given("il a réservé la place maintenant pour {int} minutes")
    public void ilAReserveMaintenant(int minutes) throws Exception {
        reserver(dans(0), minutes, "4242 4242 4242 4242");
        assertThat(reponse.getStatus()).isEqualTo(201);
    }

    @When("il annule sa réservation")
    public void ilAnnule() throws Exception {
        reponse = appeler(delete("/api/reservations/" + reservationId), null);
        assertThat(reponse.getStatus()).isEqualTo(200);
    }

    @When("il signale son arrivée")
    public void ilArrive() throws Exception {
        reponse = appeler(post("/api/reservations/" + reservationId + "/arrivee"), null);
    }

    @Then("la réservation est confirmée")
    public void confirmee() throws Exception {
        assertThat(reponse.getStatus()).isEqualTo(201);
        assertThat(lire("$.statut")).isEqualTo("CONFIRMEE");
    }

    @Then("il a payé 2,40 €")
    public void aPaye() throws Exception {
        assertThat(((Number) JsonPath.read(corps(), "$.montantPaye")).doubleValue()).isEqualTo(2.40);
    }

    @Then("il est remboursé de 2,40 €")
    public void rembourse() throws Exception {
        assertThat(((Number) JsonPath.read(corps(), "$.montantRembourse")).doubleValue()).isEqualTo(2.40);
    }

    @Then("il n'est pas remboursé")
    public void pasRembourse() throws Exception {
        assertThat((Object) JsonPath.read(corps(), "$.montantRembourse")).isNull();
    }

    @Then("son stationnement démarre jusqu'à la fin du créneau")
    public void stationnementDemarre() throws Exception {
        assertThat(reponse.getStatus()).isEqualTo(201);
        String fin = JsonPath.read(appeler(get("/api/reservations/" + reservationId), null)
                .getContentAsString(StandardCharsets.UTF_8), "$.fin");
        assertThat(lire("$.finPrevue")).startsWith(fin.substring(0, 16));
    }

    @Then("la place n'est plus libre")
    public void placeNonLibre() {
        assertThat(statutPlace()).isNotEqualTo(StatutPlace.LIBRE);
    }

    @Then("la place est toujours libre")
    public void placeLibre() {
        assertThat(statutPlace()).isEqualTo(StatutPlace.LIBRE);
    }

    @Then("la place est occupée")
    public void placeOccupee() {
        assertThat(statutPlace()).isEqualTo(StatutPlace.OCCUPEE);
    }

    @Then("le paiement est refusé")
    public void paiementRefuse() {
        assertThat(reponse.getStatus()).isEqualTo(402);
    }

    @Then("le paiement est refusé avec le code {string}")
    @Then("la réservation est refusée avec le code {string}")
    public void refuseAvecCode(String code) throws Exception {
        assertThat(reponse.getStatus()).isBetween(400, 499);
        assertThat(lire("$.code")).isEqualTo(code);
    }

    // ---------- Calendrier (SCRUM-34, critère repris de Jira) ----------

    @Given("un utilisateur a connecté son calendrier professionnel")
    public void calendrierConnecte() throws Exception {
        adresseCalendrier = JsonPath.read(appeler(post("/api/calendrier"), "{\"fournisseur\": \"GOOGLE\"}")
                .getContentAsString(StandardCharsets.UTF_8), "$.adresseFlux");
    }

    @When("il réserve une place")
    public void ilReserveUnePlace() throws Exception {
        reserver(dans(120), 60, "4242 4242 4242 4242");
        assertThat(reponse.getStatus()).isEqualTo(201);
    }

    @Then("un événement correspondant est créé dans son calendrier")
    public void evenementCree() throws Exception {
        String flux = mockMvc.perform(get(adresseCalendrier)).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8).replace("\r\n ", "");
        assertThat(flux).contains("UID:reservation-" + reservationId + "@").contains("STATUS:CONFIRMED");
    }

    // ---------- Amendes ----------

    @Given("une amende de 35 € sur son véhicule")
    public void uneAmende() {
        Utilisateur conducteur = utilisateurRepository.findByEmailIgnoreCase(email).orElseThrow();
        Utilisateur agent = utilisateurRepository.save(new Utilisateur("Agent", "Test", "agent-" + UUID.randomUUID() + "@example.com", "x", Role.AGENT));
        String plaque = "ZZ-" + (100 + (int) (Math.random() * 899)) + "-ZZ";
        Vehicule vehicule = vehiculeRepository.save(new Vehicule(plaque, TypeVehicule.VOITURE, conducteur));
        Infraction infraction = new Infraction(plaque, vehicule, place.getZone(), place, null, agent,
                MotifInfraction.STATIONNEMENT_EXPIRE, LocalDateTime.now().minusHours(1));
        infraction.setMontant(new BigDecimal("35.00"));
        amendeId = infractionRepository.save(infraction).getId();
    }

    @When("il paie son amende avec la carte {string}")
    public void ilPaieSonAmende(String carte) throws Exception {
        reponse = appeler(post("/api/amendes/" + amendeId + "/paiement"), "{\"moyen\": \"CB\", \"numeroCarte\": \"" + carte + "\"}");
    }

    @Given("il a payé son amende")
    public void aPayeSonAmende() throws Exception {
        ilPaieSonAmende("4242 4242 4242 4242");
        assertThat(reponse.getStatus()).isEqualTo(200);
    }

    @Then("l'amende est payée")
    public void amendePayee() throws Exception {
        assertThat(reponse.getStatus()).isEqualTo(200);
        assertThat(lire("$.statut")).isEqualTo("PAYEE");
    }

    // ---------- Allocation (SCRUM-65) ----------

    @Given("la place est attribuée à un employé pour les {int} prochaines heures")
    public void placeAttribuee(int heures) {
        Utilisateur employe = utilisateurRepository.save(new Utilisateur("Employé", "Test", "employe-" + UUID.randomUUID() + "@example.com", "x", Role.AGENT));
        Utilisateur gestionnaire = utilisateurRepository.save(new Utilisateur("Gestion", "Test", "gestion-" + UUID.randomUUID() + "@example.com", "x", Role.GESTIONNAIRE));
        LocalDateTime maintenant = LocalDateTime.now();
        allocationRepository.save(new AllocationPlace(place, employe, gestionnaire, maintenant.minusMinutes(1), maintenant.plusHours(heures), maintenant));
    }

    @Then("la place n'apparaît pas parmi les places libres")
    public void pasParmiLesLibres() throws Exception {
        String libres = appeler(get("/api/zones/" + place.getZone().getId() + "/places?statut=LIBRE"), null)
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(libres).doesNotContain("\"id\":" + place.getId() + ",");
    }

    // ---------- outils ----------

    private void reserver(LocalDateTime debut, int minutes, String carte) throws Exception {
        reponse = appeler(post("/api/reservations"), "{\"placeId\": " + place.getId() + ", \"debut\": \"" + debut
                + "\", \"dureeMinutes\": " + minutes + ", \"moyen\": \"CB\", \"numeroCarte\": \"" + carte + "\"}");
        if (reponse.getStatus() == 201) reservationId = ((Number) JsonPath.read(corps(), "$.id")).longValue();
    }

    private MockHttpServletResponse appeler(MockHttpServletRequestBuilder requete, String json) throws Exception {
        if (jeton != null) requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
        if (json != null) requete.contentType(MediaType.APPLICATION_JSON).content(json);
        return mockMvc.perform(requete).andReturn().getResponse();
    }

    private String corps() throws Exception {
        return reponse.getContentAsString(StandardCharsets.UTF_8);
    }

    private String lire(String chemin) throws Exception {
        return String.valueOf((Object) JsonPath.read(corps(), chemin));
    }

    private StatutPlace statutPlace() {
        return placeRepository.findById(place.getId()).orElseThrow().getStatut();
    }

    private static LocalDateTime dans(int minutes) {
        return LocalDateTime.now().plusMinutes(minutes).truncatedTo(ChronoUnit.MINUTES);
    }
}
