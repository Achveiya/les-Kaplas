package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US11 - Tableau de bord de l'agent. Chaque test est annulé à la fin (@Transactional). */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AgentControllerTest {

    private static final String MOT_DE_PASSE = "un-mot-de-passe";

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
    private StationnementRepository stationnementRepository;

    @Autowired
    private InfractionRepository infractionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Parking gare;
    private Zone gareA;
    private Zone gareB;
    private Utilisateur agent;
    private Utilisateur collegue;
    private String jetonAgent;
    private LocalDateTime maintenant;

    @BeforeEach
    void preparerDonnees() throws Exception {
        gare = parkingRepository.save(new Parking("Parking Gare", "1 rue G", 48.84, 2.55, new BigDecimal("2.00")));
        gareA = zoneRepository.save(new Zone(gare, "A", "Niveau 0 - Zone A", 0));
        gareB = zoneRepository.save(new Zone(gare, "B", "Niveau -1 - Zone B", -1));
        agent = compte("agent.tdb@example.com", Role.AGENT);
        collegue = compte("collegue.tdb@example.com", Role.AGENT);
        compte("conducteur.tdb@example.com", Role.CONDUCTEUR);
        jetonAgent = connecter("agent.tdb@example.com");
        maintenant = LocalDateTime.now().withNano(0);
    }

    @Test
    void compteLesPlacesDeChaqueZoneEtDeChaqueParkingParStatut() throws Exception {
        place(gareA, "A01", StatutPlace.LIBRE);
        place(gareA, "A02", StatutPlace.LIBRE);
        place(gareA, "A03", StatutPlace.OCCUPEE);
        place(gareA, "A04", StatutPlace.RESERVEE);
        place(gareB, "B01", StatutPlace.OCCUPEE);
        place(gareB, "B02", StatutPlace.HORS_SERVICE);

        String reponse = tableauDeBord().andExpect(status().isOk())
                .andExpect(jsonPath("$.genereLe").exists())
                .andReturn().getResponse().getContentAsString();

        String parking = "$.occupation[?(@.parkingId == " + gare.getId() + ")]";
        assertThat((List<Integer>) JsonPath.read(reponse, parking + ".places")).containsExactly(6);
        assertThat((List<Integer>) JsonPath.read(reponse, parking + ".libres")).containsExactly(2);
        assertThat((List<Integer>) JsonPath.read(reponse, parking + ".occupees")).containsExactly(2);
        assertThat((List<Integer>) JsonPath.read(reponse, parking + ".reservees")).containsExactly(1);
        assertThat((List<Integer>) JsonPath.read(reponse, parking + ".horsService")).containsExactly(1);
        // Zones triées par niveau : B (-1) puis A (0).
        assertThat((List<String>) JsonPath.read(reponse, parking + ".zones[*].zone"))
                .containsExactly("B", "A");
        assertThat((List<Integer>) JsonPath.read(reponse, parking + ".zones[1].places"))
                .containsExactly(4);
    }

    @Test
    void listeLesVehiculesAControlerDuPlusAncienDepassementAuPlusRecent() throws Exception {
        Stationnement recent = stationner("EF-456-GH", TypeVehicule.UTILITAIRE, gareA, "A01", maintenant.minusMinutes(10));
        stationner("JK-012-LM", TypeVehicule.MOTO, gareB, "B01", maintenant.minusMinutes(45));
        stationner("GH-789-JK", TypeVehicule.VOITURE, gareA, "A02", maintenant.plusHours(1));

        tableauDeBord()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAControler").value(2))
                .andExpect(jsonPath("$.aControler", hasSize(2)))
                .andExpect(jsonPath("$.aControler[0].immatriculation").value("JK-012-LM"))
                .andExpect(jsonPath("$.aControler[0].typeVehicule").value("MOTO"))
                .andExpect(jsonPath("$.aControler[0].zone").value("B"))
                .andExpect(jsonPath("$.aControler[0].place").value("B01"))
                .andExpect(jsonPath("$.aControler[0].parking").value("Parking Gare"))
                .andExpect(jsonPath("$.aControler[0].minutesDepassement").value(greaterThanOrEqualTo(45)))
                .andExpect(jsonPath("$.aControler[1].immatriculation").value("EF-456-GH"))
                .andExpect(jsonPath("$.aControler[1].stationnementId").value(recent.getId()))
                .andExpect(jsonPath("$.occupation[0].aControler").value(2))
                .andExpect(jsonPath("$.occupation[0].zones[0].aControler").value(1))
                .andExpect(jsonPath("$.occupation[0].zones[1].aControler").value(1));
    }

    @Test
    void unVehiculeDejaVerbaliseRepartiOuQuiAPayeDeNouveauNEstPlusAControler() throws Exception {
        // Déjà verbalisé pour ce dépassement.
        Stationnement verbalise = stationner("AA-111-AA", TypeVehicule.VOITURE, gareA, "A01", maintenant.minusMinutes(30));
        infraction("AA-111-AA", verbalise, MotifInfraction.STATIONNEMENT_EXPIRE, agent, maintenant.minusMinutes(5));
        // Verbalisé, mais l'infraction a été annulée : il reste à contrôler.
        Stationnement annule = stationner("BB-222-BB", TypeVehicule.VOITURE, gareA, "A02", maintenant.minusMinutes(30));
        infraction("BB-222-BB", annule, MotifInfraction.STATIONNEMENT_EXPIRE, agent, maintenant.minusMinutes(5))
                .setStatut(StatutInfraction.ANNULEE);
        // Reparti : stationnement terminé.
        stationner("CC-333-CC", TypeVehicule.VOITURE, gareA, "A03", maintenant.minusMinutes(30))
                .setStatut(StatutStationnement.TERMINE);
        // A payé un nouveau stationnement, encore valide.
        Stationnement ancien = stationner("DD-444-DD", TypeVehicule.VOITURE, gareA, "A04", maintenant.minusMinutes(30));
        stationnementRepository.save(new Stationnement(ancien.getVehicule(), place(gareA, "A05", StatutPlace.OCCUPEE),
                null, maintenant.minusMinutes(20), maintenant.plusHours(1)));

        tableauDeBord()
                .andExpect(jsonPath("$.totalAControler").value(1))
                .andExpect(jsonPath("$.aControler[0].immatriculation").value("BB-222-BB"));
    }

    @Test
    void resumeLaJourneeDeLAgentConnecte() throws Exception {
        Infraction a = infraction("AA-111-AA", null, MotifInfraction.STATIONNEMENT_GENANT, agent, maintenant.minusMinutes(5));
        a.setMontant(new BigDecimal("35.00"));
        a.marquerTransmise("SIMU-AVIS-1");
        Infraction b = infraction("BB-222-BB", null, MotifInfraction.PLACE_NON_AUTORISEE, agent, maintenant.minusMinutes(3));
        b.setMontant(new BigDecimal("135.00"));
        b.marquerEchecTemporaire("Le service ne répond pas.", false);
        Infraction annulee = infraction("CC-333-CC", null, MotifInfraction.AUTRE, agent, maintenant.minusMinutes(2));
        annulee.setMontant(new BigDecimal("35.00"));
        annulee.setStatut(StatutInfraction.ANNULEE);
        annulee.marquerTransmise("SIMU-AVIS-2");
        // Hier, refusée par le service distant : pas dans la journée, mais toujours à reprendre.
        infraction("DD-444-DD", null, MotifInfraction.AUTRE, agent, LocalDate.now().minusDays(1).atTime(10, 0))
                .marquerRejetee("Plaque inconnue.");
        // Relevée aujourd'hui par un collègue : compte pour l'équipe seulement.
        infraction("EE-555-EE", null, MotifInfraction.STATIONNEMENT_GENANT, collegue, maintenant.minusMinutes(1))
                .marquerTransmise("SIMU-AVIS-3");

        tableauDeBord()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.journee.infractionsRelevees").value(2))
                .andExpect(jsonPath("$.journee.montantTotal").value(170.00))
                .andExpect(jsonPath("$.journee.infractionsEquipe").value(3))
                .andExpect(jsonPath("$.journee.aReprendre").value(2))
                .andExpect(jsonPath("$.journee.infractionsAReprendre", hasSize(2)))
                .andExpect(jsonPath("$.journee.infractionsAReprendre[0].immatriculation").value("BB-222-BB"))
                .andExpect(jsonPath("$.journee.infractionsAReprendre[0].statutTransmission").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.journee.infractionsAReprendre[1].immatriculation").value("DD-444-DD"))
                .andExpect(jsonPath("$.journee.infractionsAReprendre[1].statutTransmission").value("REJETEE"));
    }

    @Test
    void uneJourneeSansInfractionAUnMontantDeZero() throws Exception {
        tableauDeBord()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.journee.infractionsRelevees").value(0))
                .andExpect(jsonPath("$.journee.montantTotal").value(0.00))
                .andExpect(jsonPath("$.journee.aReprendre").value(0))
                .andExpect(jsonPath("$.journee.infractionsAReprendre", hasSize(0)));
    }

    @Test
    void reserveLeTableauDeBordAuxAgents() throws Exception {
        mockMvc.perform(get("/api/agent/tableau-de-bord"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
        mockMvc.perform(get("/api/agent/tableau-de-bord")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + connecter("conducteur.tdb@example.com")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"))
                .andExpect(jsonPath("$.message").value(containsString("agents")));
    }

    private ResultActions tableauDeBord() throws Exception {
        return mockMvc.perform(get("/api/agent/tableau-de-bord").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent));
    }

    private Place place(Zone zone, String numero, StatutPlace statut) {
        Place place = new Place(zone, numero, TypePlace.STANDARD, 5.0, 2.5, null);
        place.setStatut(statut);
        return placeRepository.save(place);
    }

    /** Un stationnement commencé il y a deux heures, payé jusqu'à {@code finPrevue}, sur une place occupée. */
    private Stationnement stationner(String plaque, TypeVehicule type, Zone zone, String numeroPlace,
                                     LocalDateTime finPrevue) {
        Vehicule vehicule = vehiculeRepository.save(new Vehicule(plaque, type, null));
        return stationnementRepository.save(new Stationnement(vehicule, place(zone, numeroPlace, StatutPlace.OCCUPEE),
                null, maintenant.minusHours(2), finPrevue));
    }

    private Infraction infraction(String plaque, Stationnement stationnement, MotifInfraction motif,
                                  Utilisateur auteur, LocalDateTime date) {
        return infractionRepository.save(new Infraction(plaque, null, gareA, null, stationnement, auteur, motif, date));
    }

    private Utilisateur compte(String email, Role role) {
        return utilisateurRepository.save(new Utilisateur("Test", "Agent", email, passwordEncoder.encode(MOT_DE_PASSE), role));
    }

    /** Ouvre une session par l'API et renvoie son jeton. */
    private String connecter(String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"" + email + "\", \"motDePasse\": \"" + MOT_DE_PASSE + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.jeton");
    }
}
