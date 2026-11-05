package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.service.HistorisationOccupation;
import fr.kaplas.parkandsee.service.OccupationService;
import fr.kaplas.parkandsee.web.dto.HistoriquePlaceDto;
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
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US12 - Graphique d'évolution de l'occupation (SCRUM-67) : consultation par le gestionnaire, filtrée par parking et
 * par période, et historique d'une place. L'historisation elle-même est testée dans
 * HistorisationOccupationTest. Le traitement planifié est coupé pendant les tests : ils l'appellent avec l'heure
 * voulue. Chaque test est annulé à la fin (@Transactional).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OccupationControllerTest {

    private static final String MOT_DE_PASSE = "un-mot-de-passe";
    private static final LocalDate JOUR = LocalDate.of(2026, 3, 10);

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
    private HistorisationOccupation historisation;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private OccupationService occupationService;

    private Parking gare;
    private Parking mairie;
    private Zone gareA;
    private Zone gareB;
    private List<Place> placesA;
    private List<Place> placesB;
    private Place placeMairie;
    private String jetonGestionnaire;

    @BeforeEach
    void preparerDonnees() throws Exception {
        gare = parkingRepository.save(new Parking("Parking Gare", "1 rue G", 48.84, 2.55, new BigDecimal("2.00")));
        mairie = parkingRepository.save(new Parking("Parking Mairie", "2 rue M", 48.85, 2.55, new BigDecimal("1.80")));
        gareA = zoneRepository.save(new Zone(gare, "A", "Niveau 0 - Zone A", 0));
        gareB = zoneRepository.save(new Zone(gare, "B", "Niveau -1 - Zone B", -1));
        Zone mairieA = zoneRepository.save(new Zone(mairie, "A", "Niveau 0 - Zone A", 0));
        placesA = List.of(place(gareA, "A01"), place(gareA, "A02"), place(gareA, "A03"), place(gareA, "A04"));
        placesB = List.of(place(gareB, "B01"), place(gareB, "B02"), place(gareB, "B03"), place(gareB, "B04"));
        placeMairie = place(mairieA, "A01");
        place(mairieA, "A02");
        statuts(placesB, StatutPlace.LIBRE, StatutPlace.LIBRE, StatutPlace.LIBRE, StatutPlace.HORS_SERVICE);

        compte("gestionnaire.occ@example.com", Role.GESTIONNAIRE);
        compte("agent.occ@example.com", Role.AGENT);
        compte("conducteur.occ@example.com", Role.CONDUCTEUR);
        jetonGestionnaire = connecter("gestionnaire.occ@example.com");
    }

    @Test
    void afficheLEvolutionDeLOccupationDUnParkingSurUnePeriode() throws Exception {
        historiserMatinee();

        occupation("parkingId", gare.getId().toString(), "du", JOUR.toString(), "au", JOUR.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parkingId").value(gare.getId()))
                .andExpect(jsonPath("$.parking").value("Parking Gare"))
                .andExpect(jsonPath("$.du").value("2026-03-10"))
                .andExpect(jsonPath("$.au").value("2026-03-10"))
                .andExpect(jsonPath("$.pasMinutes").value(15))
                .andExpect(jsonPath("$.nombreReleves").value(3))
                // Places en service : 8 - 1 hors service = 7 ; prises : 1, puis 6, puis 3.
                .andExpect(jsonPath("$.points", hasSize(3)))
                .andExpect(jsonPath("$.points[*].debut").value(contains(
                        "2026-03-10T08:00:00", "2026-03-10T08:15:00", "2026-03-10T08:30:00")))
                .andExpect(jsonPath("$.points[*].taux").value(contains(14.3, 85.7, 42.9)))
                .andExpect(jsonPath("$.points[1].places").value(8.0))
                .andExpect(jsonPath("$.points[1].libres").value(1.0))
                .andExpect(jsonPath("$.points[1].occupees").value(5.0))
                .andExpect(jsonPath("$.points[1].reservees").value(1.0))
                .andExpect(jsonPath("$.points[1].horsService").value(1.0))
                .andExpect(jsonPath("$.tauxMoyen").value(47.6))
                .andExpect(jsonPath("$.pic.date").value("2026-03-10T08:15:00"))
                .andExpect(jsonPath("$.pic.taux").value(85.7));
    }

    @Test
    void filtreParParkingEtParPeriode() throws Exception {
        historiserMatinee();
        // La veille : en dehors de la période demandée.
        statuts(placesA, StatutPlace.OCCUPEE, StatutPlace.OCCUPEE, StatutPlace.OCCUPEE, StatutPlace.OCCUPEE);
        historisation.historiser(JOUR.minusDays(1).atTime(23, 45));

        // Le parking de la mairie (2 places, 1 occupée à chaque relevé) n'est pas compté avec la gare.
        occupation("parkingId", mairie.getId().toString(), "du", JOUR.toString(), "au", JOUR.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreReleves").value(3))
                .andExpect(jsonPath("$.points[*].taux").value(contains(50.0, 50.0, 50.0)));

        // Sans parking : tous les parkings additionnés, 10 places dont 9 en service.
        occupation("du", JOUR.toString(), "au", JOUR.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parkingId").value(nullValue()))
                .andExpect(jsonPath("$.parking").value(nullValue()))
                .andExpect(jsonPath("$.points[0].places").value(10.0))
                .andExpect(jsonPath("$.points[0].taux").value(22.2));

        // La veille seule.
        occupation("parkingId", gare.getId().toString(), "du", JOUR.minusDays(1).toString(),
                "au", JOUR.minusDays(1).toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreReleves").value(1))
                .andExpect(jsonPath("$.points[0].debut").value("2026-03-09T23:45:00"));
    }

    @Test
    void regroupeLesRelevesParIntervallesSurUnePeriodeLongue() throws Exception {
        historiserMatinee();

        // 7 jours : un point par heure, moyenne des trois relevés de 8 h.
        occupation("parkingId", gare.getId().toString(), "du", JOUR.minusDays(6).toString(), "au", JOUR.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pasMinutes").value(60))
                .andExpect(jsonPath("$.nombreReleves").value(3))
                .andExpect(jsonPath("$.points", hasSize(1)))
                .andExpect(jsonPath("$.points[0].debut").value("2026-03-10T08:00:00"))
                .andExpect(jsonPath("$.points[0].taux").value(47.6))
                .andExpect(jsonPath("$.points[0].tauxMax").value(85.7))
                .andExpect(jsonPath("$.points[0].occupees").value(3.0))
                .andExpect(jsonPath("$.points[0].reservees").value(0.3));

        // 30 jours : un point toutes les 6 heures ; un an : un point par jour.
        occupation("du", JOUR.minusDays(29).toString(), "au", JOUR.toString())
                .andExpect(jsonPath("$.pasMinutes").value(360));
        occupation("du", JOUR.minusDays(365).toString(), "au", JOUR.toString())
                .andExpect(jsonPath("$.pasMinutes").value(1440));
    }

    @Test
    void unePeriodeSansReleveRenvoieUneCourbeVide() throws Exception {
        occupation("parkingId", gare.getId().toString(), "du", JOUR.toString(), "au", JOUR.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreReleves").value(0))
                .andExpect(jsonPath("$.points", hasSize(0)))
                .andExpect(jsonPath("$.tauxMoyen").value(nullValue()))
                .andExpect(jsonPath("$.pic").value(nullValue()));
    }

    @Test
    void sansPeriodeAfficheLesSeptDerniersJours() throws Exception {
        LocalDate aujourdhui = LocalDate.now();
        occupation("parkingId", gare.getId().toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.du").value(aujourdhui.minusDays(6).toString()))
                .andExpect(jsonPath("$.au").value(aujourdhui.toString()));
    }

    @Test
    void refuseUnParkingInconnuOuUnePeriodeInvalide() throws Exception {
        Long inconnu = parkingRepository.findAll().stream().map(Parking::getId).max(Comparator.naturalOrder())
                .orElseThrow() + 1000;
        occupation("parkingId", inconnu.toString())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARKING_INCONNU"));
        occupation("du", "10/03/2026")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DATE_INVALIDE"));
        occupation("du", "2026-03-10", "au", "2026-03-09")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"));
        occupation("du", "2025-01-01", "au", "2026-03-10")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_TROP_LONGUE"));
    }

    @Test
    void reserveLeSuiviAuxGestionnaires() throws Exception {
        mockMvc.perform(get("/api/gestionnaire/occupation"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/gestionnaire/occupation")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + connecter("agent.occ@example.com")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"))
                .andExpect(jsonPath("$.message", containsString("gestionnaires")));
        mockMvc.perform(get("/api/gestionnaire/occupation")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + connecter("conducteur.occ@example.com")))
                .andExpect(status().isForbidden());
    }

    @Test
    void afficheLHistoriqueDUnePlaceSurUnePeriode() throws Exception {
        Place place = placesA.get(1);
        // La veille au soir : libre. Le jour suivi : 2 h occupée le matin, réservée 30 min, puis 1 h occupée.
        occupationService.changerStatut(place, StatutPlace.OCCUPEE, JOUR.minusDays(1).atTime(18, 0));
        occupationService.changerStatut(place, StatutPlace.LIBRE, JOUR.minusDays(1).atTime(19, 0));
        occupationService.changerStatut(place, StatutPlace.OCCUPEE, JOUR.atTime(8, 0));
        occupationService.changerStatut(place, StatutPlace.LIBRE, JOUR.atTime(10, 0));
        occupationService.changerStatut(place, StatutPlace.RESERVEE, JOUR.atTime(13, 30));
        occupationService.changerStatut(place, StatutPlace.OCCUPEE, JOUR.atTime(14, 0));
        occupationService.changerStatut(place, StatutPlace.LIBRE, JOUR.atTime(15, 0));

        historiquePlace(place, "du", JOUR.toString(), "au", JOUR.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value("A02"))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.parking").value("Parking Gare"))
                .andExpect(jsonPath("$.statutActuel").value("LIBRE"))
                .andExpect(jsonPath("$.periodes", hasSize(6)))
                .andExpect(jsonPath("$.periodes[*].statut")
                        .value(contains("LIBRE", "OCCUPEE", "LIBRE", "RESERVEE", "OCCUPEE", "LIBRE")))
                .andExpect(jsonPath("$.periodes[0].debut").value("2026-03-10T00:00:00"))
                .andExpect(jsonPath("$.periodes[0].minutes").value(480))
                .andExpect(jsonPath("$.periodes[5].fin").value("2026-03-11T00:00:00"))
                // 3 h 30 prises sur 24 h en service ; deux stationnements, 1 h 30 en moyenne.
                .andExpect(jsonPath("$.tauxOccupation").value(14.6))
                .andExpect(jsonPath("$.occupations").value(2))
                .andExpect(jsonPath("$.dureeMoyenneOccupationMinutes").value(90));
    }

    @Test
    void lHistoriqueDUnePlaceCommenceAuPremierChangementEtSArreteMaintenant() {
        Place place = placesA.get(2);
        occupationService.changerStatut(place, StatutPlace.OCCUPEE, JOUR.atTime(6, 0));
        occupationService.changerStatut(place, StatutPlace.HORS_SERVICE, JOUR.atTime(9, 0));

        HistoriquePlaceDto historique = occupationService.historiquePlace(place.getId(), JOUR.toString(),
                JOUR.toString(), JOUR.atTime(12, 0));

        // Avant le premier changement, le statut est inconnu ; le temps hors service ne compte pas.
        assertThat(historique.periodes()).extracting(HistoriquePlaceDto.Periode::statut)
                .containsExactly(null, StatutPlace.OCCUPEE, StatutPlace.HORS_SERVICE);
        assertThat(historique.periodes().get(2).fin()).isEqualTo(JOUR.atTime(12, 0));
        assertThat(historique.tauxOccupation()).isEqualTo(100.0);
        assertThat(historique.occupations()).isEqualTo(1);

        HistoriquePlaceDto sansChangement = occupationService.historiquePlace(placesA.get(3).getId(),
                JOUR.toString(), JOUR.toString(), JOUR.atTime(12, 0));
        assertThat(sansChangement.periodes()).extracting(HistoriquePlaceDto.Periode::statut).containsExactly((StatutPlace) null);
        assertThat(sansChangement.tauxOccupation()).isNull();
        assertThat(sansChangement.dureeMoyenneOccupationMinutes()).isNull();
    }

    @Test
    void refuseUnePlaceInconnueOuUnePeriodeTropLonguePourUnePlace() throws Exception {
        Long inconnue = placeRepository.findAll().stream().map(Place::getId).max(Comparator.naturalOrder())
                .orElseThrow() + 1000;
        mockMvc.perform(get("/api/gestionnaire/places/" + inconnue + "/historique")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonGestionnaire))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_INCONNUE"));
        historiquePlace(placeMairie, "du", "2026-03-01", "au", "2026-04-01")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_TROP_LONGUE"));
        historiquePlace(placeMairie, "du", "2026-03-01", "au", "2026-03-31")
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/gestionnaire/places/" + placeMairie.getId() + "/historique")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + connecter("agent.occ@example.com")))
                .andExpect(status().isForbidden());
    }

    /**
     * Trois relevés de 8 h à 8 h 30. Gare : zone A (4 places) et zone B (4 places dont 1 hors service) ;
     * mairie : 2 places dont 1 occupée.
     */
    private void historiserMatinee() {
        placeMairie.setStatut(StatutPlace.OCCUPEE);
        statuts(placesA, StatutPlace.OCCUPEE, StatutPlace.LIBRE, StatutPlace.LIBRE, StatutPlace.LIBRE);
        historisation.historiser(JOUR.atTime(8, 0));
        statuts(placesA, StatutPlace.OCCUPEE, StatutPlace.OCCUPEE, StatutPlace.OCCUPEE, StatutPlace.RESERVEE);
        statuts(placesB, StatutPlace.OCCUPEE, StatutPlace.OCCUPEE, StatutPlace.LIBRE, StatutPlace.HORS_SERVICE);
        historisation.historiser(JOUR.atTime(8, 15));
        statuts(placesA, StatutPlace.OCCUPEE, StatutPlace.OCCUPEE, StatutPlace.LIBRE, StatutPlace.LIBRE);
        statuts(placesB, StatutPlace.OCCUPEE, StatutPlace.LIBRE, StatutPlace.LIBRE, StatutPlace.HORS_SERVICE);
        historisation.historiser(JOUR.atTime(8, 30));
    }

    private ResultActions occupation(String... parametres) throws Exception {
        var requete = get("/api/gestionnaire/occupation").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonGestionnaire);
        for (int i = 0; i < parametres.length; i += 2) {
            requete.param(parametres[i], parametres[i + 1]);
        }
        return mockMvc.perform(requete);
    }

    private ResultActions historiquePlace(Place place, String... parametres) throws Exception {
        var requete = get("/api/gestionnaire/places/" + place.getId() + "/historique")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonGestionnaire);
        for (int i = 0; i < parametres.length; i += 2) {
            requete.param(parametres[i], parametres[i + 1]);
        }
        return mockMvc.perform(requete);
    }

    private void statuts(List<Place> places, StatutPlace... statuts) {
        for (int i = 0; i < places.size(); i++) {
            places.get(i).setStatut(statuts[i]);
        }
        placeRepository.saveAll(places);
    }

    private Place place(Zone zone, String numero) {
        return placeRepository.save(new Place(zone, numero, TypePlace.STANDARD, 5.0, 2.5, null));
    }

    private Utilisateur compte(String email, Role role) {
        return utilisateurRepository.save(new Utilisateur("Test", "Compte", email, passwordEncoder.encode(MOT_DE_PASSE), role));
    }

    /** Ouvre une session par l'API et renvoie son jeton. */
    private String connecter(String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"" + email + "\", \"motDePasse\": \"" + MOT_DE_PASSE + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(reponse, "$.jeton");
    }
}
