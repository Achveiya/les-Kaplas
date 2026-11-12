package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.AllocationPlaceRepository;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReservationRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.service.PaiementService;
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
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SCRUM-26 - Allocation des places aux employés (SCRUM-65). Chaque test est annulé à la fin (@Transactional) : il ne
 * laisse aucune donnée aux autres classes de test. La notification (simulée) est testée à part, dans
 * {@link AllocationNotificationTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AllocationControllerTest {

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
    private AllocationPlaceRepository allocationRepository;

    @Autowired
    private VehiculeRepository vehiculeRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Parking gare;
    private Parking mairie;
    private Place placeA01;
    private Place placeA02;
    private Place placeHorsService;
    private Place placeMairie;
    private Utilisateur gestionnaire;
    private Utilisateur agent;
    private Utilisateur collegue;
    private Utilisateur conducteur;
    private String jetonGestionnaire;

    @BeforeEach
    void preparerDonnees() throws Exception {
        gare = parkingRepository.save(new Parking("Parking Allocation", "1 rue A", 48.84, 2.55, new BigDecimal("2.00")));
        mairie = parkingRepository.save(new Parking("Parking Mairie Allocation", "2 rue M", 48.85, 2.56, new BigDecimal("1.80")));
        Zone zoneGare = zoneRepository.save(new Zone(gare, "A", "Zone A", 0));
        Zone zoneMairie = zoneRepository.save(new Zone(mairie, "M", "Zone M", -1));
        placeA01 = placeRepository.save(new Place(zoneGare, "A01", TypePlace.STANDARD, 5.0, 2.5, null));
        placeA02 = placeRepository.save(new Place(zoneGare, "A02", TypePlace.STANDARD, 5.0, 2.5, null));
        placeHorsService = new Place(zoneGare, "A03", TypePlace.STANDARD, 5.0, 2.5, null);
        placeHorsService.setStatut(StatutPlace.HORS_SERVICE);
        placeRepository.save(placeHorsService);
        placeMairie = placeRepository.save(new Place(zoneMairie, "M01", TypePlace.STANDARD, 5.0, 2.5, null));

        gestionnaire = compte("Roux", "Nathalie", "nathalie.alloc@example.com", Role.GESTIONNAIRE);
        agent = compte("Durand", "Sami", "sami.alloc@example.com", Role.AGENT);
        collegue = compte("Benali", "Karim", "karim.alloc@example.com", Role.AGENT);
        conducteur = compte("Martin", "Camille", "camille.alloc@example.com", Role.CONDUCTEUR);
        jetonGestionnaire = connecter("nathalie.alloc@example.com");
    }

    // ---- Allouer une place ----

    @Test
    void alloueUnePlaceAUnEmployeEtRenvoieLAllocation() throws Exception {
        LocalDateTime debut = dans(60);
        LocalDateTime fin = debut.plusDays(7);

        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), debut, fin)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.statut").value("A_VENIR"))
                .andExpect(jsonPath("$.debut").value(containsString(debut.toString())))
                .andExpect(jsonPath("$.fin").value(containsString(fin.toString())))
                .andExpect(jsonPath("$.place").value("A01"))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.niveau").value(0))
                .andExpect(jsonPath("$.parking").value("Parking Allocation"))
                .andExpect(jsonPath("$.employeId").value(agent.getId().intValue()))
                .andExpect(jsonPath("$.employe").value("Sami Durand"))
                .andExpect(jsonPath("$.employeEmail").value("sami.alloc@example.com"))
                .andExpect(jsonPath("$.attribuePar").value("Nathalie Roux"))
                // La notification simulée réussit : l'employé est marqué comme prévenu.
                .andExpect(jsonPath("$.notifieeLe").isNotEmpty())
                .andExpect(jsonPath("$.revoqueeLe").value(nullValue()));

        assertThat(allocationRepository.count()).isEqualTo(1);
        AllocationPlace allocation = allocationRepository.findAll().get(0);
        assertThat(allocation.getEmploye().getEmail()).isEqualTo("sami.alloc@example.com");
        assertThat(allocation.getAttribueePar().getEmail()).isEqualTo("nathalie.alloc@example.com");
    }

    @Test
    void uneAllocationDejaCommenceeEstEnCours() throws Exception {
        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(-120), dans(60 * 24))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("EN_COURS"));
    }

    @Test
    void alloueAussiUnePlaceAUnGestionnaire() throws Exception {
        allouer(jetonGestionnaire, placeA01.getId(), gestionnaire.getId(), dans(10), dans(600))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employe").value("Nathalie Roux"));
    }

    // ---- Accès réservé aux gestionnaires ----

    @Test
    void refuseLesRequetesSansSession() throws Exception {
        mockMvc.perform(post("/api/allocations").contentType(MediaType.APPLICATION_JSON)
                        .content(corps(placeA01.getId(), agent.getId(), dans(60), dans(120))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
        mockMvc.perform(get("/api/allocations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/allocations/employes")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/allocations/1")).andExpect(status().isUnauthorized());

        assertThat(allocationRepository.count()).isZero();
    }

    @Test
    void refuseLesComptesQuiNeSontPasGestionnaires() throws Exception {
        for (String email : new String[] {"camille.alloc@example.com", "sami.alloc@example.com"}) {
            String jeton = connecter(email);
            allouer(jeton, placeA01.getId(), agent.getId(), dans(60), dans(120))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ACCES_REFUSE"));
            mockMvc.perform(avecJeton(get("/api/allocations"), jeton)).andExpect(status().isForbidden());
            mockMvc.perform(avecJeton(get("/api/allocations/employes"), jeton)).andExpect(status().isForbidden());
            mockMvc.perform(avecJeton(delete("/api/allocations/1"), jeton)).andExpect(status().isForbidden());
        }

        assertThat(allocationRepository.count()).isZero();
    }

    // ---- Employé, place et période invalides ----

    @Test
    void refuseUnEmployeInconnu() throws Exception {
        allouer(jetonGestionnaire, placeA01.getId(), 987654L, dans(60), dans(120))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EMPLOYE_INCONNU"));
    }

    @Test
    void refuseUnCompteConducteur() throws Exception {
        allouer(jetonGestionnaire, placeA01.getId(), conducteur.getId(), dans(60), dans(120))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMPTE_NON_EMPLOYE"))
                .andExpect(jsonPath("$.message").value(containsString("employé")));

        assertThat(allocationRepository.count()).isZero();
    }

    @Test
    void refuseUnePlaceInconnueOuHorsService() throws Exception {
        allouer(jetonGestionnaire, 987654L, agent.getId(), dans(60), dans(120))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_INCONNUE"));
        allouer(jetonGestionnaire, placeHorsService.getId(), agent.getId(), dans(60), dans(120))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_HORS_SERVICE"));

        assertThat(allocationRepository.count()).isZero();
    }

    @Test
    void exigeLaPlaceEtLEmploye() throws Exception {
        envoyer(jetonGestionnaire, "{\"employeId\": " + agent.getId() + ", \"debut\": \"" + dans(60) + "\", \"fin\": \""
                + dans(120) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLACE_REQUISE"));
        envoyer(jetonGestionnaire, "{\"placeId\": " + placeA01.getId() + ", \"debut\": \"" + dans(60) + "\", \"fin\": \""
                + dans(120) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPLOYE_REQUIS"));
    }

    @Test
    void refuseUnePeriodeInvalide() throws Exception {
        // La fin avant le début, ou égale au début.
        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(120), dans(60))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"));
        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(60), dans(60))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"));
        // Une période déjà terminée.
        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(-120), dans(-10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"))
                .andExpect(jsonPath("$.message").value(containsString("déjà passée")));
        // Plus d'un an.
        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(60), dans(60).plusDays(367))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"));
        // Dates absentes ou mal écrites.
        envoyer(jetonGestionnaire, "{\"placeId\": " + placeA01.getId() + ", \"employeId\": " + agent.getId()
                + ", \"fin\": \"" + dans(120) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"));
        envoyer(jetonGestionnaire, "{\"placeId\": " + placeA01.getId() + ", \"employeId\": " + agent.getId()
                + ", \"debut\": \"demain\", \"fin\": \"" + dans(120) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"))
                .andExpect(jsonPath("$.message").value(containsString("AAAA-MM-JJTHH:MM")));

        assertThat(allocationRepository.count()).isZero();
    }

    @Test
    void accepteUneAllocationDUnAnExactement() throws Exception {
        LocalDateTime debut = dans(60);
        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), debut, debut.plusDays(366))
                .andExpect(status().isCreated());
    }

    // ---- Une place n'a qu'une allocation à la fois ----

    @Test
    void refuseUneAllocationQuiChevaucheCelleDeLaMemePlace() throws Exception {
        LocalDateTime debut = dans(60 * 24);
        LocalDateTime fin = debut.plusDays(10);
        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), debut, fin).andExpect(status().isCreated());

        // Chevauchement du début, de la fin, inclusion dans la période, et période qui l'englobe.
        for (LocalDateTime[] periode : new LocalDateTime[][] {
                {debut.minusDays(2), debut.plusDays(1)},
                {fin.minusDays(1), fin.plusDays(3)},
                {debut.plusDays(2), debut.plusDays(4)},
                {debut.minusDays(1), fin.plusDays(1)}}) {
            allouer(jetonGestionnaire, placeA01.getId(), collegue.getId(), periode[0], periode[1])
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("PLACE_DEJA_ALLOUEE"));
        }

        assertThat(allocationRepository.count()).isEqualTo(1);
    }

    @Test
    void accepteDesPeriodesQuiSeSuiventEtUneAutrePlace() throws Exception {
        LocalDateTime debut = dans(60 * 24);
        LocalDateTime fin = debut.plusDays(10);
        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), debut, fin).andExpect(status().isCreated());

        // Juste après (elle commence à l'heure exacte où l'autre finit) et juste avant.
        allouer(jetonGestionnaire, placeA01.getId(), collegue.getId(), fin, fin.plusDays(5)).andExpect(status().isCreated());
        allouer(jetonGestionnaire, placeA01.getId(), collegue.getId(), debut.minusDays(5), debut)
                .andExpect(status().isCreated());
        // La même période sur une autre place.
        allouer(jetonGestionnaire, placeA02.getId(), collegue.getId(), debut, fin).andExpect(status().isCreated());

        assertThat(allocationRepository.count()).isEqualTo(4);
    }

    @Test
    void uneAllocationRevoqueeNeBloquePlusLaPlace() throws Exception {
        LocalDateTime debut = dans(60);
        LocalDateTime fin = debut.plusDays(3);
        Long allocationId = idDe(allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), debut, fin)
                .andExpect(status().isCreated()));

        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", allocationId), jetonGestionnaire))
                .andExpect(status().isOk());

        allouer(jetonGestionnaire, placeA01.getId(), collegue.getId(), debut, fin)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employe").value("Karim Benali"));
    }

    // ---- Liste et détail ----

    @Test
    void listeLesAllocationsDeLaPlusRecenteALaPlusAncienne() throws Exception {
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        enregistrer(placeA02, agent, maintenant.minusDays(10), maintenant.minusDays(2));
        enregistrer(placeA01, agent, maintenant.minusDays(1), maintenant.plusDays(5));
        enregistrer(placeMairie, collegue, maintenant.plusDays(3), maintenant.plusDays(9));

        mockMvc.perform(avecJeton(get("/api/allocations"), jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].statut").value(contains("A_VENIR", "EN_COURS", "TERMINEE")))
                .andExpect(jsonPath("$[*].place").value(contains("M01", "A01", "A02")));
    }

    @Test
    void filtreLesAllocationsParParking() throws Exception {
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        enregistrer(placeA01, agent, maintenant.minusDays(1), maintenant.plusDays(5));
        enregistrer(placeMairie, collegue, maintenant.plusDays(3), maintenant.plusDays(9));

        mockMvc.perform(avecJeton(get("/api/allocations").param("parkingId", gare.getId().toString()), jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].place").value("A01"))
                .andExpect(jsonPath("$[0].parking").value("Parking Allocation"));
        mockMvc.perform(avecJeton(get("/api/allocations").param("parkingId", mairie.getId().toString()), jetonGestionnaire))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].place").value("M01"))
                .andExpect(jsonPath("$[0].niveau").value(-1));
        mockMvc.perform(avecJeton(get("/api/allocations").param("parkingId", "987654"), jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void renvoieLeDetailDUneAllocation() throws Exception {
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        AllocationPlace allocation = enregistrer(placeA01, agent, maintenant.minusDays(1), maintenant.plusDays(5));

        mockMvc.perform(avecJeton(get("/api/allocations/{id}", allocation.getId()), jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(allocation.getId().intValue()))
                .andExpect(jsonPath("$.statut").value("EN_COURS"))
                .andExpect(jsonPath("$.employe").value("Sami Durand"));
        mockMvc.perform(avecJeton(get("/api/allocations/{id}", 987654), jetonGestionnaire))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ALLOCATION_INCONNUE"));
    }

    // ---- Révocation ----

    @Test
    void revoqueUneAllocationAVenir() throws Exception {
        Long allocationId = idDe(allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(60), dans(600))
                .andExpect(status().isCreated()));

        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", allocationId), jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REVOQUEE"))
                .andExpect(jsonPath("$.revoqueeLe").isNotEmpty());

        mockMvc.perform(avecJeton(get("/api/allocations/{id}", allocationId), jetonGestionnaire))
                .andExpect(jsonPath("$.statut").value("REVOQUEE"));
    }

    @Test
    void revoqueUneAllocationEnCours() throws Exception {
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        AllocationPlace allocation = enregistrer(placeA01, agent, maintenant.minusDays(1), maintenant.plusDays(5));

        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", allocation.getId()), jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REVOQUEE"));
    }

    @Test
    void refuseDeRevoquerDeuxFoisUneAllocationTermineeOuInconnue() throws Exception {
        Long allocationId = idDe(allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(60), dans(600))
                .andExpect(status().isCreated()));
        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", allocationId), jetonGestionnaire))
                .andExpect(status().isOk());
        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", allocationId), jetonGestionnaire))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALLOCATION_CLOTUREE"))
                .andExpect(jsonPath("$.message").value(containsString("déjà révoquée")));

        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        AllocationPlace terminee = enregistrer(placeA02, agent, maintenant.minusDays(10), maintenant.minusDays(2));
        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", terminee.getId()), jetonGestionnaire))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALLOCATION_CLOTUREE"))
                .andExpect(jsonPath("$.message").value(containsString("terminée")));

        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", 987654), jetonGestionnaire))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ALLOCATION_INCONNUE"));
    }

    // ---- Employés ----

    @Test
    void listeLesEmployesParOrdreAlphabetiqueSansLesConducteurs() throws Exception {
        String reponse = mockMvc.perform(avecJeton(get("/api/allocations/employes"), jetonGestionnaire))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> employes = JsonPath.read(reponse, "$");

        // Les comptes de ce test, dans l'ordre alphabétique des noms : Benali, Durand, Roux. Pas de conducteur.
        List<Map<String, Object>> ceux = employes.stream()
                .filter(employe -> ((String) employe.get("email")).endsWith(".alloc@example.com"))
                .toList();
        List<Object> emails = ceux.stream().map(employe -> employe.get("email")).toList();
        assertThat(emails).containsExactly(
                "karim.alloc@example.com", "sami.alloc@example.com", "nathalie.alloc@example.com");
        assertThat(ceux.get(0)).containsEntry("prenom", "Karim").containsEntry("nom", "Benali")
                .containsEntry("role", "AGENT");
        assertThat(ceux.get(2)).containsEntry("role", "GESTIONNAIRE");
        // Aucun mot de passe ni empreinte n'est renvoyé.
        assertThat(ceux.get(0)).doesNotContainKey("motDePasseHash");
    }

    // ---- Disponibilité pour les autres usagers (SCRUM-65) ----

    @Test
    void unePlaceAlloueeEnCoursNEstPlusDisponible() throws Exception {
        mockMvc.perform(get("/api/parkings/{id}", gare.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(2));
        enregistrer(placeA01, agent, dans(-60), dans(24 * 60));

        // Elle n'est plus comptée parmi les places libres, du parking comme de la zone...
        mockMvc.perform(get("/api/parkings/{id}", gare.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(1));
        mockMvc.perform(get("/api/parkings")).andExpect(jsonPath("$[?(@.nom == 'Parking Allocation')].nbPlacesLibres").value(contains(1)));
        mockMvc.perform(get("/api/parkings/{id}/zones", gare.getId())).andExpect(jsonPath("$[0].nbPlacesLibres").value(1));
        // ... ni proposée comme libre : elle est présentée comme réservée.
        mockMvc.perform(get("/api/zones/{id}/places", placeA01.getZone().getId()).param("statut", "LIBRE"))
                .andExpect(jsonPath("$[*].numero").value(contains("A02")));
        mockMvc.perform(get("/api/zones/{id}/places", placeA01.getZone().getId()))
                .andExpect(jsonPath("$[?(@.numero == 'A01')].statut").value(contains("RESERVEE")));
        mockMvc.perform(get("/api/places/{id}", placeA01.getId())).andExpect(jsonPath("$.statut").value("RESERVEE"));
        // Le statut enregistré de la place ne change pas : c'est l'allocation, avec ses dates, qui fait foi.
        assertThat(placeRepository.findById(placeA01.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void unePlaceAlloueeEstRefuseeALaReservationEtAuPaiement() throws Exception {
        vehiculeDeTest();
        enregistrer(placeA01, agent, dans(-60), dans(24 * 60));
        String jetonConducteur = connecter("camille.alloc@example.com");

        reserver(jetonConducteur, placeA01.getId(), dans(30), 60)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_INDISPONIBLE"))
                .andExpect(jsonPath("$.message").value(containsString("personnel du parking")));
        payer(placeA01.getId(), 60).andExpect(status().isConflict());
        // L'autre place, elle, reste réservable.
        reserver(jetonConducteur, placeA02.getId(), dans(30), 60).andExpect(status().isCreated());
    }

    @Test
    void uneAllocationAVenirNeBloqueQueLesPeriodesQuiLaChevauchent() throws Exception {
        vehiculeDeTest();
        enregistrer(placeA01, agent, dans(3 * 60), dans(10 * 60)); // commence dans 3 h
        mockMvc.perform(get("/api/parkings/{id}", gare.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(2));

        // 1 h de stationnement maintenant : avant l'allocation, accepté.
        payer(placeA01.getId(), 60).andExpect(status().isCreated());
        // Une réservation dont le créneau déborde sur l'allocation est refusée.
        String jetonConducteur = connecter("camille.alloc@example.com");
        reserver(jetonConducteur, placeA02.getId(), dans(60), 60).andExpect(status().isCreated());
        enregistrer(placeA02, collegue, dans(4 * 60), dans(10 * 60));
        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", premiereReservation()), jetonConducteur))
                .andExpect(status().isOk());
        reserver(jetonConducteur, placeA02.getId(), dans(3 * 60), 120)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_INDISPONIBLE"));
    }

    @Test
    void laPlaceNEstBloqueeQuePendantLaPeriodeDeLAllocation() throws Exception {
        vehiculeDeTest();
        String jeton = connecter("camille.alloc@example.com");
        // Allocation terminée il y a 1 h : la place est de nouveau visible, réservable et payable.
        enregistrer(placeA01, agent, dans(-3 * 60), dans(-60));
        mockMvc.perform(get("/api/zones/{id}/places", placeA01.getZone().getId()).param("statut", "LIBRE"))
                .andExpect(jsonPath("$[?(@.numero == 'A01')]").isNotEmpty());
        reserver(jeton, placeA01.getId(), dans(60), 60).andExpect(status().isCreated());

        // Allocation en cours sur une autre place : invisible, ni réservable ni payable…
        enregistrer(placeA02, agent, dans(-30), dans(2 * 60));
        mockMvc.perform(get("/api/zones/{id}/places", placeA02.getZone().getId()).param("statut", "LIBRE"))
                .andExpect(jsonPath("$[?(@.numero == 'A02')]").isEmpty());
        payer(placeA02.getId(), 30).andExpect(status().isConflict());
    }

    @Test
    void laRevocationRendLaPlaceDisponible() throws Exception {
        Long id = idDe(allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(0), dans(24 * 60)));
        mockMvc.perform(get("/api/parkings/{id}", gare.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(1));

        mockMvc.perform(avecJeton(delete("/api/allocations/{id}", id), jetonGestionnaire)).andExpect(status().isOk());

        mockMvc.perform(get("/api/parkings/{id}", gare.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(2));
        mockMvc.perform(get("/api/places/{id}", placeA01.getId())).andExpect(jsonPath("$.statut").value("LIBRE"));
    }

    @Test
    void neCommencePasUneAllocationSurUnePlaceOccupeeEnCeMoment() throws Exception {
        placeA01.setStatut(StatutPlace.OCCUPEE);
        placeRepository.save(placeA01);

        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(0), dans(24 * 60))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_OCCUPEE"));
        // Plus tard, quand le conducteur sera reparti, l'allocation est possible.
        allouer(jetonGestionnaire, placeA01.getId(), agent.getId(), dans(24 * 60), dans(48 * 60))
                .andExpect(status().isCreated());
    }

    // ---- Outils ----

    /** Le véhicule utilisé par la réservation et le paiement (le véhicule de test de l'application). */
    private void vehiculeDeTest() {
        vehiculeRepository.save(new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, null));
    }

    private ResultActions reserver(String jeton, Long placeId, LocalDateTime debut, int dureeMinutes) throws Exception {
        return mockMvc.perform(avecJeton(post("/api/reservations"), jeton).contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeId\": " + placeId + ", \"debut\": \"" + debut + "\", \"dureeMinutes\": " + dureeMinutes + ", \"moyen\": \"CB\", \"numeroCarte\": \"4242 4242 4242 4242\"}"));
    }

    /** Un paiement sans compte, avec la carte de test acceptée. */
    private ResultActions payer(Long placeId, int dureeMinutes) throws Exception {
        return mockMvc.perform(post("/api/paiements").contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeId\": " + placeId + ", \"dureeMinutes\": " + dureeMinutes
                        + ", \"moyen\": \"CB\", \"numeroCarte\": \"4242 4242 4242 4242\"}"));
    }

    private Long premiereReservation() {
        return reservationRepository.findAll().get(0).getId();
    }

    /** Une heure à la minute près, {@code minutes} minutes après maintenant (avant si négatif). */
    private static LocalDateTime dans(int minutes) {
        return LocalDateTime.now().plusMinutes(minutes).truncatedTo(ChronoUnit.MINUTES);
    }

    private static String corps(Long placeId, Long employeId, LocalDateTime debut, LocalDateTime fin) {
        return "{\"placeId\": " + placeId + ", \"employeId\": " + employeId + ", \"debut\": \"" + debut
                + "\", \"fin\": \"" + fin + "\"}";
    }

    private ResultActions allouer(String jeton, Long placeId, Long employeId, LocalDateTime debut, LocalDateTime fin)
            throws Exception {
        return envoyer(jeton, corps(placeId, employeId, debut, fin));
    }

    private ResultActions envoyer(String jeton, String corps) throws Exception {
        return mockMvc.perform(avecJeton(post("/api/allocations"), jeton)
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private static MockHttpServletRequestBuilder avecJeton(MockHttpServletRequestBuilder requete, String jeton) {
        return requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
    }

    private static Long idDe(ResultActions reponse) throws Exception {
        String contenu = reponse.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(contenu, "$.id")).longValue();
    }

    /** Une allocation insérée directement, pour les cas que l'API refuse (période déjà commencée ou terminée). */
    private AllocationPlace enregistrer(Place place, Utilisateur employe, LocalDateTime debut, LocalDateTime fin) {
        return allocationRepository.save(new AllocationPlace(place, employe, gestionnaire, debut, fin,
                debut.minusDays(1)));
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
