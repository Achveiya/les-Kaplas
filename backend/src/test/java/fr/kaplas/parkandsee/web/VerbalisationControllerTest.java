package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutTransmission;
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
import fr.kaplas.parkandsee.service.ApiVerbalisationDistante;
import fr.kaplas.parkandsee.service.RelanceTransmissions;
import fr.kaplas.parkandsee.service.SimulateurApiVerbalisation;
import org.junit.jupiter.api.AfterEach;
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
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US13 - Verbalisation d'un véhicule par un agent, enregistrement local et envoi à l'API de verbalisation à distance
 * (simulée). Chaque test est annulé à la fin (@Transactional). Les tests de test/resources/application.properties
 * coupent la relance planifiée et limitent l'envoi à 3 tentatives.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VerbalisationControllerTest {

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
    private SimulateurApiVerbalisation simulateur;

    @Autowired
    private RelanceTransmissions relance;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Zone zoneA;
    private Zone zoneB;
    private String jetonAgent;

    @BeforeEach
    void preparerDonnees() throws Exception {
        Parking parking = parkingRepository.save(
                new Parking("Parking Verbalisation", "3 rue V, Noisy-le-Grand", 48.84, 2.55, new BigDecimal("2.00")));
        zoneA = zoneRepository.save(new Zone(parking, "A", "Niveau 0 - Zone A", 0));
        zoneB = zoneRepository.save(new Zone(parking, "B", "Niveau -1 - Zone B", -1));

        Utilisateur agent = new Utilisateur("Durand", "Sami", "agent.verbalisation@example.com",
                passwordEncoder.encode(MOT_DE_PASSE), Role.AGENT);
        agent.setNumeroBadge("BADGE-TEST");
        utilisateurRepository.save(agent);
        utilisateurRepository.save(new Utilisateur("Martin", "Camille", "conducteur.verbalisation@example.com",
                passwordEncoder.encode(MOT_DE_PASSE), Role.CONDUCTEUR));
        jetonAgent = connecter("agent.verbalisation@example.com");
    }

    @AfterEach
    void retablirLeServiceDistant() {
        simulateur.simulerPanne(false);
    }

    @Test
    void verbaliseUnStationnementExpireEtTransmetLAvis() throws Exception {
        Stationnement stationnement = stationner(vehicule("EF-456-GH", TypeVehicule.UTILITAIRE), "A15",
                LocalDateTime.now().minusMinutes(20));

        String reponse = verbaliser("""
                {"plaque": "ef456gh", "motif": "STATIONNEMENT_EXPIRE", "commentaire": "Ticket expiré"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.immatriculation").value("EF-456-GH"))
                .andExpect(jsonPath("$.typeVehicule").value("UTILITAIRE"))
                .andExpect(jsonPath("$.motif").value("STATIONNEMENT_EXPIRE"))
                .andExpect(jsonPath("$.statut").value("EMISE"))
                .andExpect(jsonPath("$.montant").value(35.00))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.place").value("A15"))
                .andExpect(jsonPath("$.agent").value("Sami D."))
                .andExpect(jsonPath("$.commentaire").value("Ticket expiré"))
                .andExpect(jsonPath("$.statutTransmission").value("TRANSMISE"))
                .andExpect(jsonPath("$.referenceExterne").value(startsWith("SIMU-AVIS-")))
                .andExpect(jsonPath("$.messageTransmission").value(nullValue()))
                .andExpect(jsonPath("$.tentativesTransmission").value(1))
                .andReturn().getResponse().getContentAsString();

        // Enregistrée en base, rattachée au stationnement expiré.
        Infraction infraction = infractionRepository.findAvecDetailsById(((Number) JsonPath.read(reponse, "$.id")).longValue())
                .orElseThrow();
        assertThat(infraction.getStationnement().getId()).isEqualTo(stationnement.getId());
        assertThat(infraction.getStatutTransmission()).isEqualTo(StatutTransmission.TRANSMISE);
        assertThat(infraction.getReferenceExterne()).isEqualTo(JsonPath.read(reponse, "$.referenceExterne"));

        // Elle apparaît aussitôt dans l'historique de la zone (US14).
        mockMvc.perform(get("/api/infractions").param("zoneId", zoneA.getId().toString()).header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.infractions[0].referenceExterne").value(startsWith("SIMU-AVIS-")));
    }

    @Test
    void refuseDeVerbaliserPourDefautDePaiementUnVehiculeEnRegle() throws Exception {
        stationner(vehicule("AB-123-CD", TypeVehicule.VOITURE), "A01", LocalDateTime.now().plusHours(1));

        for (String motif : new String[] {"STATIONNEMENT_EXPIRE", "AUCUN_STATIONNEMENT"}) {
            verbaliser("{\"plaque\": \"AB-123-CD\", \"motif\": \"" + motif + "\"}")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("VEHICULE_EN_REGLE"));
        }
        assertThat(infractionRepository.count()).isZero();

        // Un stationnement gênant se verbalise même si le stationnement est payé.
        verbaliser("{\"plaque\": \"AB-123-CD\", \"motif\": \"STATIONNEMENT_GENANT\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.motif").value("STATIONNEMENT_GENANT"))
                .andExpect(jsonPath("$.place").value("A01"));
    }

    @Test
    void refuseUnMotifQuiNeCorrespondPasAuStationnement() throws Exception {
        vehicule("JK-012-LM", TypeVehicule.MOTO);
        verbaliser("{\"plaque\": \"JK-012-LM\", \"motif\": \"STATIONNEMENT_EXPIRE\", \"zoneId\": " + zoneA.getId() + "}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MOTIF_INCOHERENT"));

        stationner(vehicule("EF-456-GH", TypeVehicule.UTILITAIRE), "A02", LocalDateTime.now().minusMinutes(5));
        verbaliser("{\"plaque\": \"EF-456-GH\", \"motif\": \"AUCUN_STATIONNEMENT\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MOTIF_INCOHERENT"))
                .andExpect(jsonPath("$.message").value(containsString("Dépassement de temps")));
        assertThat(infractionRepository.count()).isZero();
    }

    @Test
    void unVehiculeSansStationnementSeVerbaliseAvecLeLieuIndique() throws Exception {
        vehicule("JK-012-LM", TypeVehicule.MOTO);
        verbaliser("{\"plaque\": \"JK-012-LM\", \"motif\": \"AUCUN_STATIONNEMENT\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LIEU_REQUIS"));

        Place place = place(zoneB, "B07");
        verbaliser("{\"plaque\": \"JK-012-LM\", \"motif\": \"AUCUN_STATIONNEMENT\", \"placeId\": " + place.getId() + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.zone").value("B"))
                .andExpect(jsonPath("$.place").value("B07"))
                .andExpect(jsonPath("$.typeVehicule").value("MOTO"));

        // Plaque inconnue de l'application : l'infraction est enregistrée sans véhicule rattaché.
        verbaliser("{\"plaque\": \"ZZ-999-ZZ\", \"motif\": \"STATIONNEMENT_GENANT\", \"zoneId\": " + zoneA.getId() + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.immatriculation").value("ZZ-999-ZZ"))
                .andExpect(jsonPath("$.typeVehicule").value(nullValue()))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.place").value(nullValue()));
    }

    @Test
    void neVerbalisePasDeuxFoisLaMemeInfraction() throws Exception {
        stationner(vehicule("EF-456-GH", TypeVehicule.UTILITAIRE), "A02", LocalDateTime.now().minusMinutes(5));
        verbaliser("{\"plaque\": \"EF-456-GH\", \"motif\": \"STATIONNEMENT_EXPIRE\"}").andExpect(status().isCreated());
        verbaliser("{\"plaque\": \"EF-456-GH\", \"motif\": \"STATIONNEMENT_EXPIRE\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEJA_VERBALISE"));

        verbaliser("{\"plaque\": \"ZZ-999-ZZ\", \"motif\": \"STATIONNEMENT_GENANT\", \"zoneId\": " + zoneA.getId() + "}")
                .andExpect(status().isCreated());
        verbaliser("{\"plaque\": \"ZZ-999-ZZ\", \"motif\": \"STATIONNEMENT_GENANT\", \"zoneId\": " + zoneB.getId() + "}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEJA_VERBALISE"));

        assertThat(infractionRepository.count()).isEqualTo(2);
    }

    @Test
    void leMontantEstFixeParLeServeurSelonLeMotif() throws Exception {
        verbaliser("{\"plaque\": \"QR-678-ST\", \"motif\": \"PLACE_NON_AUTORISEE\", \"zoneId\": " + zoneA.getId()
                + ", \"montant\": 1}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.montant").value(135.00));

        mockMvc.perform(get("/api/infractions/bareme").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(MotifInfraction.values().length)))
                .andExpect(jsonPath("$[?(@.motif == 'STATIONNEMENT_GENANT')].montant").value(35.00))
                .andExpect(jsonPath("$[?(@.motif == 'PLACE_NON_AUTORISEE')].montant").value(135.00));
    }

    @Test
    void refuseUneVerbalisationInvalideSansRienEnregistrer() throws Exception {
        Place placeB = place(zoneB, "B01");
        String zone = ", \"zoneId\": " + zoneA.getId();
        String[][] cas = {
                {"{\"plaque\": \"AB-12\", \"motif\": \"AUTRE\"" + zone + "}", "400", "PLAQUE_INVALIDE"},
                {"{\"plaque\": \"AB-123-CD\"" + zone + "}", "400", "MOTIF_REQUIS"},
                {"{\"plaque\": \"AB-123-CD\", \"motif\": \"MAL_GARE\"" + zone + "}", "400", "MOTIF_INVALIDE"},
                {"{\"plaque\": \"AB-123-CD\", \"motif\": \"AUTRE\"" + zone + "}", "400", "COMMENTAIRE_REQUIS"},
                {"{\"plaque\": \"AB-123-CD\", \"motif\": \"AUTRE\", \"commentaire\": \"" + "x".repeat(501) + "\"" + zone + "}",
                        "400", "COMMENTAIRE_TROP_LONG"},
                {"{\"plaque\": \"AB-123-CD\", \"motif\": \"STATIONNEMENT_GENANT\", \"zoneId\": 999999}", "404", "ZONE_INCONNUE"},
                {"{\"plaque\": \"AB-123-CD\", \"motif\": \"STATIONNEMENT_GENANT\", \"placeId\": 999999}", "404", "PLACE_INCONNUE"},
                {"{\"plaque\": \"AB-123-CD\", \"motif\": \"STATIONNEMENT_GENANT\", \"placeId\": " + placeB.getId() + zone + "}",
                        "400", "LIEU_INCOHERENT"},
        };
        for (String[] unCas : cas) {
            verbaliser(unCas[0])
                    .andExpect(status().is(Integer.parseInt(unCas[1])))
                    .andExpect(jsonPath("$.code").value(unCas[2]));
        }
        assertThat(infractionRepository.count()).isZero();
    }

    @Test
    void uneInfractionRefuseeParLeServiceDistantResteEnregistree() throws Exception {
        String reponse = verbaliser("{\"plaque\": \"" + SimulateurApiVerbalisation.PLAQUE_REFUSEE
                + "\", \"motif\": \"STATIONNEMENT_GENANT\", \"zoneId\": " + zoneA.getId() + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statutTransmission").value("REJETEE"))
                .andExpect(jsonPath("$.referenceExterne").value(nullValue()))
                .andExpect(jsonPath("$.messageTransmission").value(containsString("Plaque inconnue")))
                .andReturn().getResponse().getContentAsString();

        assertThat(infractionRepository.count()).isEqualTo(1);
        mockMvc.perform(post("/api/infractions/" + JsonPath.read(reponse, "$.id") + "/transmission")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEJA_TRAITEE"));
    }

    @Test
    void siLeServiceDistantEstEnPanneLInfractionEstGardeeEtRelancee() throws Exception {
        simulateur.simulerPanne(true);
        String reponse = verbaliser("{\"plaque\": \"ZZ-999-ZZ\", \"motif\": \"STATIONNEMENT_GENANT\", \"zoneId\": "
                + zoneA.getId() + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statutTransmission").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.referenceExterne").value(nullValue()))
                .andExpect(jsonPath("$.messageTransmission").value(containsString("ne répond pas")))
                .andExpect(jsonPath("$.tentativesTransmission").value(1))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(reponse, "$.id")).longValue();
        assertThat(infractionRepository.count()).isEqualTo(1);

        // Le service est toujours en panne : la relance retente et l'infraction reste en attente.
        relance.relancer();
        assertThat(infractionRepository.findById(id).orElseThrow().getTentativesTransmission()).isEqualTo(2);

        // Le service revient : la relance suivante la transmet.
        simulateur.simulerPanne(false);
        relance.relancer();
        Infraction infraction = infractionRepository.findById(id).orElseThrow();
        assertThat(infraction.getStatutTransmission()).isEqualTo(StatutTransmission.TRANSMISE);
        assertThat(infraction.getReferenceExterne()).startsWith("SIMU-AVIS-");
        assertThat(infraction.getTentativesTransmission()).isEqualTo(3);
        assertThat(infraction.getMessageTransmission()).isNull();
    }

    @Test
    void apresLeNombreMaximalDeTentativesLInfractionPasseEnEchec() throws Exception {
        String reponse = verbaliser("{\"plaque\": \"" + SimulateurApiVerbalisation.PLAQUE_INDISPONIBLE
                + "\", \"motif\": \"STATIONNEMENT_GENANT\", \"zoneId\": " + zoneA.getId() + "}")
                .andExpect(jsonPath("$.statutTransmission").value("EN_ATTENTE"))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(reponse, "$.id")).longValue();

        relance.relancer();
        relance.relancer();
        Infraction infraction = infractionRepository.findById(id).orElseThrow();
        assertThat(infraction.getTentativesTransmission()).isEqualTo(3);
        assertThat(infraction.getStatutTransmission()).isEqualTo(StatutTransmission.ECHEC);

        // En échec, la relance automatique ne la reprend plus...
        relance.relancer();
        assertThat(infractionRepository.findById(id).orElseThrow().getTentativesTransmission()).isEqualTo(3);
        // ... mais un agent peut la renvoyer à la main.
        mockMvc.perform(post("/api/infractions/" + id + "/transmission").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutTransmission").value("ECHEC"))
                .andExpect(jsonPath("$.tentativesTransmission").value(4));
    }

    @Test
    void unAgentPeutRenvoyerTouteSuiteUneInfractionEnAttente() throws Exception {
        simulateur.simulerPanne(true);
        String reponse = verbaliser("{\"plaque\": \"ZZ-999-ZZ\", \"motif\": \"STATIONNEMENT_GENANT\", \"zoneId\": "
                + zoneA.getId() + "}").andReturn().getResponse().getContentAsString();
        Object id = JsonPath.read(reponse, "$.id");
        simulateur.simulerPanne(false);

        mockMvc.perform(post("/api/infractions/" + id + "/transmission").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutTransmission").value("TRANSMISE"))
                .andExpect(jsonPath("$.referenceExterne").value(startsWith("SIMU-AVIS-")));
        mockMvc.perform(get("/api/infractions/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutTransmission").value("TRANSMISE"));
        mockMvc.perform(get("/api/infractions/999999").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INFRACTION_INCONNUE"));
    }

    @Test
    void leServiceDistantRendLeMemeAvisPourLaMemeInfraction() {
        ApiVerbalisationDistante.Demande demande = new ApiVerbalisationDistante.Demande("PS-123456", "AB-123-CD",
                "STATIONNEMENT_EXPIRE", LocalDateTime.now(), new BigDecimal("35.00"), "adresse", "lieu", null);

        String premier = simulateur.transmettre(demande).numeroAvis();
        String second = simulateur.transmettre(demande).numeroAvis();

        assertThat(premier).startsWith("SIMU-AVIS-").isEqualTo(second);
    }

    @Test
    void reserveLaVerbalisationAuxAgents() throws Exception {
        String corps = "{\"plaque\": \"ZZ-999-ZZ\", \"motif\": \"STATIONNEMENT_GENANT\", \"zoneId\": " + zoneA.getId() + "}";
        mockMvc.perform(post("/api/infractions").contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));

        String jetonConducteur = connecter("conducteur.verbalisation@example.com");
        mockMvc.perform(post("/api/infractions").contentType(MediaType.APPLICATION_JSON).content(corps)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonConducteur))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"));
        assertThat(infractionRepository.count()).isZero();
    }

    @Test
    void lAgentJointUnePhotoDePreuveVisibleDansLHistorique() throws Exception {
        stationner(vehicule("EF-456-GH", TypeVehicule.UTILITAIRE), "A15", LocalDateTime.now().minusMinutes(20));
        String reponse = verbaliser("{\"plaque\": \"EF-456-GH\", \"motif\": \"STATIONNEMENT_EXPIRE\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.photo").value(false))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) com.jayway.jsonpath.JsonPath.read(reponse, "$.id")).longValue();
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F'};

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                                org.springframework.http.HttpMethod.PUT, "/api/infractions/{id}/photo", id)
                        .file(new org.springframework.mock.web.MockMultipartFile("photo", "preuve.jpg", "image/jpeg", jpeg))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/infractions/{id}", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(jsonPath("$.photo").value(true));
        mockMvc.perform(get("/api/infractions/{id}/photo", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType("image/jpeg"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().bytes(jpeg));
        // Sans session, la photo ne se lit pas.
        mockMvc.perform(get("/api/infractions/{id}/photo", id)).andExpect(status().isUnauthorized());
    }

    @Test
    void refuseUnFichierQuiNEstPasUneImage() throws Exception {
        stationner(vehicule("EF-456-GH", TypeVehicule.UTILITAIRE), "A15", LocalDateTime.now().minusMinutes(20));
        String reponse = verbaliser("{\"plaque\": \"EF-456-GH\", \"motif\": \"STATIONNEMENT_EXPIRE\"}")
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) com.jayway.jsonpath.JsonPath.read(reponse, "$.id")).longValue();

        // Annoncé comme une image, mais le contenu est du texte : refusé.
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                                org.springframework.http.HttpMethod.PUT, "/api/infractions/{id}/photo", id)
                        .file(new org.springframework.mock.web.MockMultipartFile("photo", "x.jpg", "image/jpeg", "pas une image".getBytes()))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(get("/api/infractions/{id}/photo", id).header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent))
                .andExpect(status().isNotFound());
    }

    private ResultActions verbaliser(String corps) throws Exception {
        return mockMvc.perform(post("/api/infractions").contentType(MediaType.APPLICATION_JSON).content(corps)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent));
    }

    private Vehicule vehicule(String immatriculation, TypeVehicule type) {
        return vehiculeRepository.save(new Vehicule(immatriculation, type, null));
    }

    private Place place(Zone zone, String numero) {
        return placeRepository.save(new Place(zone, numero, TypePlace.STANDARD, 5.0, 2.5, null));
    }

    /** Un stationnement du véhicule sur une place occupée de la zone A, commencé il y a deux heures. */
    private Stationnement stationner(Vehicule vehicule, String numeroPlace, LocalDateTime finPrevue) {
        Place place = place(zoneA, numeroPlace);
        place.setStatut(StatutPlace.OCCUPEE);
        return stationnementRepository.save(new Stationnement(vehicule, place, null,
                LocalDateTime.now().minusHours(2), finPrevue));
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
