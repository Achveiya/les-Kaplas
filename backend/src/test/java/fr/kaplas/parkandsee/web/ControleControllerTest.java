package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.PaiementRepository;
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
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chaque test est annulé à la fin (@Transactional) : il ne laisse aucune donnée aux autres classes de test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ControleControllerTest {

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
    private PaiementRepository paiementRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Zone zone;
    private String jetonAgent;

    @BeforeEach
    void preparerDonnees() throws Exception {
        Parking parking = parkingRepository.save(
                new Parking("Parking Contrôle", "1 rue C", 48.84, 2.55, new BigDecimal("2.00")));
        zone = zoneRepository.save(new Zone(parking, "A", "Zone A", 0));

        compte("agent.controle@example.com", Role.AGENT);
        compte("conducteur.controle@example.com", Role.CONDUCTEUR);
        jetonAgent = connecter("agent.controle@example.com");
    }

    @Test
    void afficheLeVehiculeEtLeStatutDeSonStationnement() throws Exception {
        LocalDateTime fin = LocalDateTime.now().plusHours(1).withNano(0);
        stationner(vehicule("AB-123-CD", TypeVehicule.VOITURE), "A01", fin);

        verifier("AB-123-CD")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.immatriculation").value("AB-123-CD"))
                .andExpect(jsonPath("$.typeVehicule").value("VOITURE"))
                .andExpect(jsonPath("$.statut").value("EN_REGLE"))
                .andExpect(jsonPath("$.parking").value("Parking Contrôle"))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.place").value("A01"))
                .andExpect(jsonPath("$.finPrevue").value(containsString(fin.toLocalDate().toString())))
                .andExpect(jsonPath("$.controleLe").exists());
    }

    @Test
    void unVehiculeEnRegleNeProposeAucuneVerbalisation() throws Exception {
        stationner(vehicule("AB-123-CD", TypeVehicule.VOITURE), "A01", LocalDateTime.now().plusMinutes(5));

        verifier("AB-123-CD")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EN_REGLE"))
                .andExpect(jsonPath("$.motif").value(nullValue()))
                .andExpect(jsonPath("$.messageMotif").value(nullValue()))
                .andExpect(jsonPath("$.verbalisationPossible").value(false));
    }

    @Test
    void unStationnementExpireMetLeVehiculeEnInfractionAvecLeMotif() throws Exception {
        stationner(vehicule("EF-456-GH", TypeVehicule.UTILITAIRE), "A02", LocalDateTime.now().minusMinutes(20));

        verifier("EF-456-GH")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EN_INFRACTION"))
                .andExpect(jsonPath("$.motif").value("STATIONNEMENT_EXPIRE"))
                .andExpect(jsonPath("$.messageMotif").value(containsString("Stationnement expiré depuis")))
                .andExpect(jsonPath("$.verbalisationPossible").value(true))
                .andExpect(jsonPath("$.place").value("A02"));
    }

    @Test
    void unVehiculeSansStationnementEnCoursEstEnInfraction() throws Exception {
        vehicule("JK-012-LM", TypeVehicule.MOTO);
        // Un stationnement terminé ne compte pas : le conducteur est reparti.
        Stationnement termine = stationner(vehicule("GH-789-JK", TypeVehicule.VOITURE), "A03",
                LocalDateTime.now().plusMinutes(30));
        termine.setStatut(StatutStationnement.TERMINE);

        verifier("JK-012-LM")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EN_INFRACTION"))
                .andExpect(jsonPath("$.motif").value("AUCUN_STATIONNEMENT"))
                .andExpect(jsonPath("$.verbalisationPossible").value(true))
                .andExpect(jsonPath("$.place").value(nullValue()));
        verifier("GH-789-JK")
                .andExpect(jsonPath("$.statut").value("EN_INFRACTION"))
                .andExpect(jsonPath("$.motif").value("AUCUN_STATIONNEMENT"));
    }

    @Test
    void unStationnementValideLEmporteSurUnAncienStationnementExpire() throws Exception {
        Vehicule vehicule = vehicule("AB-123-CD", TypeVehicule.VOITURE);
        stationner(vehicule, "A01", LocalDateTime.now().minusHours(3));
        stationner(vehicule, "A02", LocalDateTime.now().plusMinutes(40));

        verifier("AB-123-CD")
                .andExpect(jsonPath("$.statut").value("EN_REGLE"))
                .andExpect(jsonPath("$.place").value("A02"));
    }

    @Test
    void signaleUnePlaqueInconnueSansRienEnregistrer() throws Exception {
        long vehicules = vehiculeRepository.count();

        verifier("ZZ-999-ZZ")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VEHICULE_INCONNU"))
                .andExpect(jsonPath("$.message").value(containsString("Aucun véhicule correspondant")));

        // Le contrôle ne fait que lire : ni véhicule, ni stationnement, ni paiement n'est créé.
        assertThat(vehiculeRepository.count()).isEqualTo(vehicules);
        assertThat(stationnementRepository.count()).isZero();
        assertThat(paiementRepository.count()).isZero();
    }

    @Test
    void refuseUnePlaqueMalSaisieEtInviteALaCorriger() throws Exception {
        for (String saisie : new String[] {"", "AB-12-CD", "1234 AB 75", "AB-123-CDE", "A1-123-CD", "AB_123_CD"}) {
            verifier(saisie)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("PLAQUE_INVALIDE"))
                    .andExpect(jsonPath("$.message").value(containsString("AA-123-AA")));
        }
        mockMvc.perform(get("/api/controle/verifier").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLAQUE_INVALIDE"));
    }

    @Test
    void accepteUnePlaqueSaisieEnMinusculesOuSansTirets() throws Exception {
        stationner(vehicule("AB-123-CD", TypeVehicule.VOITURE), "A01", LocalDateTime.now().plusHours(1));

        for (String saisie : new String[] {"ab-123-cd", "AB123CD", " ab 123 cd "}) {
            verifier(saisie)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.immatriculation").value("AB-123-CD"));
        }
    }

    @Test
    void reserveLeControleAuxAgentsAuthentifies() throws Exception {
        vehicule("AB-123-CD", TypeVehicule.VOITURE);

        mockMvc.perform(get("/api/controle/verifier").param("plaque", "AB-123-CD"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));

        String jetonConducteur = connecter("conducteur.controle@example.com");
        mockMvc.perform(get("/api/controle/verifier").param("plaque", "AB-123-CD")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonConducteur))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"))
                .andExpect(jsonPath("$.immatriculation").doesNotExist());
    }

    private ResultActions verifier(String plaque) throws Exception {
        return mockMvc.perform(get("/api/controle/verifier").param("plaque", plaque)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent));
    }

    private void compte(String email, Role role) {
        utilisateurRepository.save(new Utilisateur("Test", "Contrôle", email, passwordEncoder.encode(MOT_DE_PASSE), role));
    }

    /** Ouvre une session par l'API et renvoie son jeton. */
    private String connecter(String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"" + email + "\", \"motDePasse\": \"" + MOT_DE_PASSE + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.jeton");
    }

    private Vehicule vehicule(String immatriculation, TypeVehicule type) {
        return vehiculeRepository.save(new Vehicule(immatriculation, type, null));
    }

    /** Un stationnement du véhicule sur une place occupée, commencé il y a quatre heures et payé jusqu'à l'heure donnée. */
    private Stationnement stationner(Vehicule vehicule, String numeroPlace, LocalDateTime finPrevue) {
        Place place = new Place(zone, numeroPlace, TypePlace.STANDARD, 5.0, 2.5, null);
        place.setStatut(StatutPlace.OCCUPEE);
        placeRepository.save(place);
        return stationnementRepository.save(new Stationnement(vehicule, place, null,
                LocalDateTime.now().minusHours(4), finPrevue));
    }
}
