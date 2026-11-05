package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.ReleveOccupation;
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
import fr.kaplas.parkandsee.repository.ReleveOccupationRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Jira US13 - Tableau de bord analytique du gestionnaire (GET /api/statistiques/tableau-de-bord).
 *
 * Les données sont posées sur la journée d'hier, pour que les résultats ne dépendent pas de l'heure du test. Parking
 * analysé : zone A (4 places en service et 1 hors service) et zone B (2 places), soit 6 places en service. Hier :
 * <ul>
 *   <li>relevés d'occupation (US12) à 0 h (0 place prise sur 6), 8 h (3), 9 h (6, dont 1 réservée) et 10 h (1) ;</li>
 *   <li>stationnements : A01 de 8 h à 10 h, A02 de 8 h 30 à 9 h 30, B01 de 9 h à 11 h (sortie réelle inconnue : fin
 *       prévue), A05 (hors service) de 8 h à 12 h ; B02 de 22 h avant-hier à 2 h hier n'a pas commencé hier ;</li>
 *   <li>2 infractions en zone A (plus une annulée, et une avant-hier, toutes deux ignorées).</li>
 * </ul>
 * Occupation : 10 places prises sur 4 relevés x 6 places = 41,7 %. Pic : le relevé de 9 h, 6 places sur 6.
 * Chaque test est annulé à la fin (@Transactional).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StatistiquesControllerTest {

    private static final String ADRESSE = "/api/statistiques/tableau-de-bord";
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
    private VehiculeRepository vehiculeRepository;

    @Autowired
    private StationnementRepository stationnementRepository;

    @Autowired
    private InfractionRepository infractionRepository;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private ReleveOccupationRepository releveRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private LocalDate hier;
    private Parking parking;
    private Parking autreParking;
    private Zone zoneA;
    private Zone zoneB;
    private Vehicule vehicule;
    private Utilisateur agent;
    private String jetonGestionnaire;

    @BeforeEach
    void preparerDonnees() throws Exception {
        hier = LocalDate.now().minusDays(1);
        parking = parkingRepository.save(new Parking("Parking Statistiques", "1 rue S", 48.84, 2.55, new BigDecimal("2.00")));
        autreParking = parkingRepository.save(new Parking("Parking Voisin", "2 rue V", 48.85, 2.56, new BigDecimal("1.80")));
        zoneA = zoneRepository.save(new Zone(parking, "A", "Niveau 0 - Zone A", 0));
        zoneB = zoneRepository.save(new Zone(parking, "B", "Niveau -1 - Zone B", -1));
        Zone zoneVoisine = zoneRepository.save(new Zone(autreParking, "V", "Zone V", 0));

        Place a01 = place(zoneA, "A01");
        Place a02 = place(zoneA, "A02");
        place(zoneA, "A03");
        place(zoneA, "A04");
        Place horsService = place(zoneA, "A05");
        horsService.setStatut(StatutPlace.HORS_SERVICE);
        placeRepository.save(horsService);
        Place b01 = place(zoneB, "B01");
        Place b02 = place(zoneB, "B02");
        Place v01 = place(zoneVoisine, "V01");
        place(zoneVoisine, "V02");

        vehicule = vehiculeRepository.save(new Vehicule("ZZ-100-AA", TypeVehicule.VOITURE, null));
        agent = compte("Durand", "Sami", "sami.stats@example.com", Role.AGENT);
        compte("Martin", "Camille", "camille.stats@example.com", Role.CONDUCTEUR);
        compte("Roux", "Nathalie", "nathalie.stats@example.com", Role.GESTIONNAIRE);
        jetonGestionnaire = connecter("nathalie.stats@example.com");

        // Relevés de l'historisation (US12) : libres, occupées, réservées, hors service.
        releve(zoneA, hier.atTime(0, 0), 4, 0, 0, 1);
        releve(zoneB, hier.atTime(0, 0), 2, 0, 0, 0);
        releve(zoneA, hier.atTime(8, 0), 2, 2, 0, 1);
        releve(zoneB, hier.atTime(8, 0), 1, 1, 0, 0);
        releve(zoneA, hier.atTime(9, 0), 0, 3, 1, 1);
        releve(zoneB, hier.atTime(9, 0), 0, 2, 0, 0);
        releve(zoneA, hier.atTime(10, 0), 4, 0, 0, 1);
        releve(zoneB, hier.atTime(10, 0), 1, 1, 0, 0);
        releve(zoneA, hier.minusDays(1).atTime(22, 0), 3, 1, 0, 1);
        releve(zoneB, hier.minusDays(1).atTime(22, 0), 2, 0, 0, 0);
        releve(zoneVoisine, hier.atTime(9, 0), 0, 2, 0, 0);

        stationnementTermine(a01, hier.atTime(8, 0), hier.atTime(10, 0));
        stationnementTermine(a02, hier.atTime(8, 30), hier.atTime(9, 30));
        stationnementRepository.save(new Stationnement(vehicule, b01, null, hier.atTime(9, 0), hier.atTime(11, 0)));
        stationnementTermine(b02, hier.minusDays(1).atTime(22, 0), hier.atTime(2, 0));
        // Hors service : pas dans la capacité, mais compté dans les stationnements (la demande).
        stationnementTermine(horsService, hier.atTime(8, 0), hier.atTime(12, 0));
        // Autre parking : seulement dans le tableau de bord de tous les parkings.
        stationnementTermine(v01, hier.atTime(8, 0), hier.atTime(18, 0));

        infraction(zoneA, MotifInfraction.STATIONNEMENT_EXPIRE, hier.atTime(10, 0), StatutInfraction.EMISE);
        infraction(zoneA, MotifInfraction.AUCUN_STATIONNEMENT, hier.atTime(11, 0), StatutInfraction.PAYEE);
        infraction(zoneA, MotifInfraction.STATIONNEMENT_GENANT, hier.atTime(12, 0), StatutInfraction.ANNULEE);
        infraction(zoneA, MotifInfraction.AUCUN_STATIONNEMENT, hier.minusDays(1).atTime(12, 0), StatutInfraction.EMISE);
        infraction(zoneVoisine, MotifInfraction.PLACE_NON_AUTORISEE, hier.atTime(15, 0), StatutInfraction.EMISE);
    }

    // ---- Critère d'acceptation : les indicateurs clés ----

    @Test
    void calculeLesIndicateursClesDuneJournee() throws Exception {
        consulter(hier, hier, parking.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parking.id").value(parking.getId().intValue()))
                .andExpect(jsonPath("$.parking.nom").value("Parking Statistiques"))
                .andExpect(jsonPath("$.indicateurs.places").value(6))
                .andExpect(jsonPath("$.indicateurs.tauxOccupationMoyen").value(41.7))
                // Stationnements commencés hier, place hors service comprise : la demande a bien eu lieu.
                .andExpect(jsonPath("$.indicateurs.stationnements").value(4))
                .andExpect(jsonPath("$.indicateurs.dureeMoyenneMinutes").value(135))
                .andExpect(jsonPath("$.indicateurs.infractions").value(2))
                .andExpect(jsonPath("$.indicateurs.tauxInfractions").value(50.0));
    }

    @Test
    void trouveLePicDAffluenceEtLHeureDePointe() throws Exception {
        consulter(hier, hier, parking.getId())
                .andExpect(jsonPath("$.indicateurs.pic.debut").value(containsString(hier.atTime(9, 0).toString())))
                .andExpect(jsonPath("$.indicateurs.pic.fin").value(containsString(hier.atTime(9, 15).toString())))
                .andExpect(jsonPath("$.indicateurs.pic.tauxOccupation").value(100.0))
                .andExpect(jsonPath("$.indicateurs.pic.placesOccupees").value(6.0))
                .andExpect(jsonPath("$.indicateurs.heureDePointe").value(9))
                .andExpect(jsonPath("$.indicateurs.tauxOccupationHeureDePointe").value(100.0));
    }

    @Test
    void donneLesSeriesDesGraphiques() throws Exception {
        consulter(hier, hier, parking.getId())
                // Par jour : la journée analysée.
                .andExpect(jsonPath("$.parJour", hasSize(1)))
                .andExpect(jsonPath("$.parJour[0].date").value(hier.toString()))
                .andExpect(jsonPath("$.parJour[0].tauxOccupation").value(41.7))
                .andExpect(jsonPath("$.parJour[0].stationnements").value(4))
                .andExpect(jsonPath("$.parJour[0].infractions").value(2))
                // Profil horaire : 24 heures ; une heure sans relevé n'a pas de taux.
                .andExpect(jsonPath("$.profilHoraire", hasSize(24)))
                .andExpect(jsonPath("$.profilHoraire[0].tauxOccupation").value(0.0))
                .andExpect(jsonPath("$.profilHoraire[2].tauxOccupation").value(nullValue()))
                .andExpect(jsonPath("$.profilHoraire[8].tauxOccupation").value(50.0))
                .andExpect(jsonPath("$.profilHoraire[9].tauxOccupation").value(100.0))
                .andExpect(jsonPath("$.profilHoraire[10].tauxOccupation").value(16.7))
                // Profil hebdomadaire : seul le jour de la semaine d'hier a des données.
                .andExpect(jsonPath("$.profilHebdomadaire", hasSize(7)))
                .andExpect(jsonPath("$.profilHebdomadaire[" + (hier.getDayOfWeek().getValue() - 1) + "].tauxOccupation").value(41.7))
                .andExpect(jsonPath("$.profilHebdomadaire[" + (hier.getDayOfWeek().getValue() % 7) + "].tauxOccupation").value(nullValue()))
                .andExpect(jsonPath("$.profilHebdomadaire[0].libelle").value("lundi"));
    }

    @Test
    void detailleParZoneEtParMotif() throws Exception {
        consulter(hier, hier, parking.getId())
                // Zone B : 4 places prises sur 4 relevés x 2 ; zone A : 6 sur 4 x 4. La plus occupée d'abord.
                .andExpect(jsonPath("$.parZone", hasSize(2)))
                .andExpect(jsonPath("$.parZone[0].code").value("B"))
                .andExpect(jsonPath("$.parZone[0].places").value(2))
                .andExpect(jsonPath("$.parZone[0].tauxOccupation").value(50.0))
                .andExpect(jsonPath("$.parZone[0].infractions").value(0))
                .andExpect(jsonPath("$.parZone[1].code").value("A"))
                .andExpect(jsonPath("$.parZone[1].places").value(4))
                .andExpect(jsonPath("$.parZone[1].tauxOccupation").value(37.5))
                .andExpect(jsonPath("$.parZone[1].infractions").value(2))
                .andExpect(jsonPath("$.parZone[1].parking").value("Parking Statistiques"))
                // Motifs : l'infraction annulée est ignorée ; à égalité, par ordre alphabétique.
                .andExpect(jsonPath("$.parMotif", hasSize(2)))
                .andExpect(jsonPath("$.parMotif[0].motif").value("AUCUN_STATIONNEMENT"))
                .andExpect(jsonPath("$.parMotif[0].nombre").value(1))
                .andExpect(jsonPath("$.parMotif[1].motif").value("STATIONNEMENT_EXPIRE"));
    }

    @Test
    void sansParkingAnalyseTousLesParkings() throws Exception {
        consulter(hier, hier, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parking").value(nullValue()))
                .andExpect(jsonPath("$.indicateurs.places").value(8))
                // 10 + 2 places prises sur 24 + 2 places relevées.
                .andExpect(jsonPath("$.indicateurs.tauxOccupationMoyen").value(46.2))
                .andExpect(jsonPath("$.indicateurs.stationnements").value(5))
                .andExpect(jsonPath("$.indicateurs.infractions").value(3))
                .andExpect(jsonPath("$.parZone", hasSize(3)));
    }

    @Test
    void unParkingSansActiviteNaNiPicNiTauxDInfractions() throws Exception {
        Parking vide = parkingRepository.save(new Parking("Parking Vide", "3 rue V", 48.8, 2.5, new BigDecimal("1.00")));
        place(zoneRepository.save(new Zone(vide, "A", "Zone A", 0)), "A01");

        consulter(hier, hier, vide.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicateurs.places").value(1))
                .andExpect(jsonPath("$.indicateurs.tauxOccupationMoyen").value(nullValue()))
                .andExpect(jsonPath("$.indicateurs.pic").value(nullValue()))
                .andExpect(jsonPath("$.indicateurs.heureDePointe").value(nullValue()))
                .andExpect(jsonPath("$.indicateurs.stationnements").value(0))
                .andExpect(jsonPath("$.indicateurs.dureeMoyenneMinutes").value(nullValue()))
                .andExpect(jsonPath("$.indicateurs.tauxInfractions").value(nullValue()));
    }

    @Test
    void unParkingSansPlaceNaPasDeTauxDOccupation() throws Exception {
        Parking sansPlace = parkingRepository.save(new Parking("Parking en travaux", "4 rue T", 48.8, 2.5, new BigDecimal("1.00")));

        consulter(hier, hier, sansPlace.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicateurs.places").value(0))
                .andExpect(jsonPath("$.indicateurs.tauxOccupationMoyen").value(nullValue()));
    }

    // ---- Règle métier : consultable par période ----

    @Test
    void lesDonneesHorsPeriodeSontIgnorees() throws Exception {
        // Avant-hier : le relevé de 22 h, le stationnement de nuit et une infraction.
        LocalDate avantHier = hier.minusDays(1);
        consulter(avantHier, avantHier, parking.getId())
                .andExpect(jsonPath("$.indicateurs.stationnements").value(1))
                .andExpect(jsonPath("$.indicateurs.infractions").value(1))
                .andExpect(jsonPath("$.profilHoraire[22].tauxOccupation").value(16.7))
                .andExpect(jsonPath("$.profilHoraire[9].tauxOccupation").value(nullValue()));
    }

    @Test
    void unePeriodeDePlusieursJoursDonneUneEntreeParJour() throws Exception {
        consulter(hier.minusDays(2), hier, parking.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode.du").value(hier.minusDays(2).toString()))
                .andExpect(jsonPath("$.periode.au").value(hier.toString()))
                .andExpect(jsonPath("$.periode.jours").value(3))
                .andExpect(jsonPath("$.parJour", hasSize(3)))
                .andExpect(jsonPath("$.parJour[0].tauxOccupation").value(nullValue()))
                .andExpect(jsonPath("$.parJour[1].infractions").value(1))
                .andExpect(jsonPath("$.parJour[2].infractions").value(2))
                .andExpect(jsonPath("$.indicateurs.stationnements").value(5))
                .andExpect(jsonPath("$.indicateurs.infractions").value(3));
    }

    @Test
    void sansDatesAnalyseLesSeptDerniersJours() throws Exception {
        LocalDate aujourdHui = LocalDate.now();
        String reponse = mockMvc.perform(get(ADRESSE).param("parkingId", parking.getId().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode.du").value(aujourdHui.minusDays(6).toString()))
                .andExpect(jsonPath("$.periode.au").value(aujourdHui.toString()))
                .andExpect(jsonPath("$.periode.jours").value(7))
                .andExpect(jsonPath("$.parJour", hasSize(7)))
                .andReturn().getResponse().getContentAsString();

        // L'analyse s'arrête maintenant : les heures à venir d'aujourd'hui ne diluent pas l'occupation.
        LocalDateTime fin = LocalDateTime.parse(JsonPath.read(reponse, "$.periode.fin"));
        assertThat(fin).isBefore(aujourdHui.plusDays(1).atStartOfDay());
        assertThat(fin).isAfter(LocalDateTime.now().minusMinutes(1));
    }

    @Test
    void lOccupationEstLaMemeQueCelleDuSuiviDeLOccupation() throws Exception {
        // Même parking, même période : même taux moyen et même pic que l'écran « Occupation » (US12).
        String suivi = mockMvc.perform(get("/api/gestionnaire/occupation")
                        .param("parkingId", parking.getId().toString())
                        .param("du", hier.toString()).param("au", hier.toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonGestionnaire))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String tableau = consulter(hier, hier, parking.getId())
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat((Double) JsonPath.read(tableau, "$.indicateurs.tauxOccupationMoyen"))
                .isEqualTo((Double) JsonPath.read(suivi, "$.tauxMoyen"));
        assertThat((Double) JsonPath.read(tableau, "$.indicateurs.pic.tauxOccupation"))
                .isEqualTo((Double) JsonPath.read(suivi, "$.pic.taux"));
        assertThat((String) JsonPath.read(tableau, "$.indicateurs.pic.debut"))
                .startsWith(JsonPath.<String>read(suivi, "$.pic.date").substring(0, 16));
    }

    @Test
    void sansDateDeDebutLaPeriodeFinitAujourdhui() throws Exception {
        LocalDate aujourdHui = LocalDate.now();
        mockMvc.perform(get(ADRESSE).param("du", aujourdHui.minusDays(2).toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonGestionnaire))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periode.au").value(aujourdHui.toString()))
                .andExpect(jsonPath("$.periode.jours").value(3));
    }

    // ---- Périodes et parking invalides ----

    @Test
    void refuseUneDateDeDebutApresLaDateDeFin() throws Exception {
        consulter(hier, hier.minusDays(1), parking.getId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"))
                .andExpect(jsonPath("$.message").value(containsString("après la date de fin")));
    }

    @Test
    void refuseUneDateMalFormee() throws Exception {
        mockMvc.perform(get(ADRESSE).param("du", "2026-13-01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonGestionnaire))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"))
                .andExpect(jsonPath("$.message").value(containsString("AAAA-MM-JJ")));
    }

    @Test
    void refuseUnePeriodeQuiCommenceDansLeFutur() throws Exception {
        LocalDate demain = LocalDate.now().plusDays(1);
        consulter(demain, demain.plusDays(3), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"))
                .andExpect(jsonPath("$.message").value(containsString("futur")));
    }

    @Test
    void refuseUnePeriodeDePlusDUnAn() throws Exception {
        consulter(hier.minusDays(366), hier, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"));
        consulter(hier.minusDays(365), hier, null).andExpect(status().isOk());
    }

    @Test
    void refuseUnParkingInconnu() throws Exception {
        consulter(hier, hier, 999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARKING_INCONNU"));
    }

    // ---- Accès réservé aux gestionnaires ----

    @Test
    void refuseLesRequetesSansSession() throws Exception {
        mockMvc.perform(get(ADRESSE)).andExpect(status().isUnauthorized());
    }

    @Test
    void refuseUnAgentEtUnConducteur() throws Exception {
        for (String email : new String[]{"sami.stats@example.com", "camille.stats@example.com"}) {
            mockMvc.perform(get(ADRESSE).header(HttpHeaders.AUTHORIZATION, "Bearer " + connecter(email)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ACCES_REFUSE"));
        }
    }

    @Test
    void laConsultationNeModifieRien() throws Exception {
        long stationnements = stationnementRepository.count();
        long infractions = infractionRepository.count();
        consulter(hier.minusDays(6), hier, null).andExpect(status().isOk());
        assertThat(stationnementRepository.count()).isEqualTo(stationnements);
        assertThat(infractionRepository.count()).isEqualTo(infractions);
    }

    // ---- Outils ----

    private ResultActions consulter(LocalDate du, LocalDate au, Long parkingId) throws Exception {
        var requete = get(ADRESSE).param("du", du.toString()).param("au", au.toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonGestionnaire);
        if (parkingId != null) requete.param("parkingId", parkingId.toString());
        return mockMvc.perform(requete);
    }

    private void releve(Zone zone, LocalDateTime date, int libres, int occupees, int reservees, int horsService) {
        releveRepository.save(new ReleveOccupation(zone, date, libres, occupees, reservees, horsService));
    }

    private Place place(Zone zone, String numero) {
        return placeRepository.save(new Place(zone, numero, TypePlace.STANDARD, 5.0, 2.5, null));
    }

    private void stationnementTermine(Place place, LocalDateTime debut, LocalDateTime fin) {
        Stationnement stationnement = new Stationnement(vehicule, place, null, debut, fin);
        stationnement.setStatut(StatutStationnement.TERMINE);
        stationnement.setFinReelle(fin);
        stationnementRepository.save(stationnement);
    }

    private void infraction(Zone zone, MotifInfraction motif, LocalDateTime date, StatutInfraction statut) {
        Infraction infraction = new Infraction("ZZ-100-AA", vehicule, zone, null, null, agent, motif, date);
        infraction.setStatut(statut);
        infractionRepository.save(infraction);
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
