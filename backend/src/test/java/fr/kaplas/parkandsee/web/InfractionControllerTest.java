package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US14 - Historique des infractions par zone. Chaque test est annulé à la fin (@Transactional) : il ne laisse aucune
 * donnée aux autres classes de test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InfractionControllerTest {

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
    private InfractionRepository infractionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Parking gare;
    private Parking mairie;
    private Zone gareA;
    private Zone gareB;
    private Zone mairieA;
    private Utilisateur agent;
    private String jetonAgent;
    private LocalDateTime maintenant;

    @BeforeEach
    void preparerDonnees() throws Exception {
        gare = parkingRepository.save(new Parking("Parking Gare", "1 rue G", 48.84, 2.55, new BigDecimal("2.00")));
        mairie = parkingRepository.save(new Parking("Parking Mairie", "1 rue M", 48.85, 2.55, new BigDecimal("1.80")));
        gareA = zoneRepository.save(new Zone(gare, "A", "Niveau 0 - Zone A", 0));
        gareB = zoneRepository.save(new Zone(gare, "B", "Niveau -1 - Zone B", -1));
        mairieA = zoneRepository.save(new Zone(mairie, "A", "Niveau 0 - Zone A", 0));

        agent = compte("agent.infractions@example.com", Role.AGENT, "Sami", "Durand");
        compte("conducteur.infractions@example.com", Role.CONDUCTEUR, "Camille", "Martin");
        jetonAgent = connecter("agent.infractions@example.com");
        maintenant = LocalDateTime.now().withNano(0);
    }

    @Test
    void listeLesInfractionsDeLaPlusRecenteALaPlusAncienneAvecLeurZone() throws Exception {
        Vehicule vehicule = vehiculeRepository.save(new Vehicule("EF-456-GH", TypeVehicule.UTILITAIRE, null));
        Infraction recente = infraction("EF-456-GH", vehicule, gareA, place(gareA, "A02"),
                MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusMinutes(5));
        recente.setMontant(new BigDecimal("35.00"));
        recente.setCommentaire("Ticket expiré depuis 20 minutes.");
        infraction("JK-012-LM", null, mairieA, null, MotifInfraction.AUCUN_STATIONNEMENT, maintenant.minusDays(2));
        infraction("AB-123-CD", null, gareB, null, MotifInfraction.AUTRE, maintenant.minusHours(3));

        historique(get("/api/infractions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.taille").value(20))
                .andExpect(jsonPath("$.infractions", hasSize(3)))
                .andExpect(jsonPath("$.infractions[0].immatriculation").value("EF-456-GH"))
                .andExpect(jsonPath("$.infractions[1].immatriculation").value("AB-123-CD"))
                .andExpect(jsonPath("$.infractions[2].immatriculation").value("JK-012-LM"))
                .andExpect(jsonPath("$.infractions[0].typeVehicule").value("UTILITAIRE"))
                .andExpect(jsonPath("$.infractions[0].motif").value("STATIONNEMENT_EXPIRE"))
                .andExpect(jsonPath("$.infractions[0].statut").value("EMISE"))
                .andExpect(jsonPath("$.infractions[0].montant").value(35.00))
                .andExpect(jsonPath("$.infractions[0].parking").value("Parking Gare"))
                .andExpect(jsonPath("$.infractions[0].parkingId").value(gare.getId()))
                .andExpect(jsonPath("$.infractions[0].zoneId").value(gareA.getId()))
                .andExpect(jsonPath("$.infractions[0].zone").value("A"))
                .andExpect(jsonPath("$.infractions[0].niveau").value(0))
                .andExpect(jsonPath("$.infractions[0].place").value("A02"))
                .andExpect(jsonPath("$.infractions[0].agent").value("Sami D."))
                .andExpect(jsonPath("$.infractions[0].commentaire").value("Ticket expiré depuis 20 minutes."))
                .andExpect(jsonPath("$.infractions[0].dateInfraction")
                        .value(containsString(maintenant.minusMinutes(5).toLocalDate().toString())))
                // Plaque inconnue de l'application et infraction sans place : pas de type ni de place.
                .andExpect(jsonPath("$.infractions[2].typeVehicule").value(nullValue()))
                .andExpect(jsonPath("$.infractions[2].place").value(nullValue()));
    }

    @Test
    void filtreLHistoriqueParZone() throws Exception {
        infraction("AA-111-AA", null, gareA, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusHours(1));
        infraction("BB-222-BB", null, gareA, null, MotifInfraction.AUCUN_STATIONNEMENT, maintenant.minusHours(2));
        infraction("CC-333-CC", null, gareB, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusHours(3));
        infraction("DD-444-DD", null, mairieA, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusHours(4));

        historique(get("/api/infractions").param("zoneId", gareA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.infractions[0].immatriculation").value("AA-111-AA"))
                .andExpect(jsonPath("$.infractions[1].immatriculation").value("BB-222-BB"));

        historique(get("/api/infractions").param("zoneId", mairieA.getId().toString()))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.infractions[0].immatriculation").value("DD-444-DD"));
    }

    @Test
    void filtreLHistoriqueParParkingParMotifParPlaqueEtParPeriode() throws Exception {
        infraction("AA-111-AA", null, gareA, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusDays(1));
        infraction("BB-222-BB", null, gareB, null, MotifInfraction.AUCUN_STATIONNEMENT, maintenant.minusDays(3));
        infraction("AA-111-AA", null, gareB, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusDays(10));
        infraction("DD-444-DD", null, mairieA, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusDays(1));

        historique(get("/api/infractions").param("parkingId", gare.getId().toString()))
                .andExpect(jsonPath("$.total").value(3));
        historique(get("/api/infractions").param("motif", "aucun_stationnement"))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.infractions[0].immatriculation").value("BB-222-BB"));
        // La plaque est lue comme au contrôle : minuscules et sans tirets acceptées.
        historique(get("/api/infractions").param("plaque", "aa111aa"))
                .andExpect(jsonPath("$.total").value(2));
        // Période : les deux jours sont inclus en entier.
        LocalDate jour = maintenant.toLocalDate();
        historique(get("/api/infractions").param("du", jour.minusDays(3).toString()).param("au", jour.toString()))
                .andExpect(jsonPath("$.total").value(3));
        historique(get("/api/infractions").param("au", jour.minusDays(5).toString()))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.infractions[0].zone").value("B"));
        // Les filtres se cumulent.
        historique(get("/api/infractions").param("zoneId", gareB.getId().toString())
                .param("motif", "STATIONNEMENT_EXPIRE").param("du", jour.minusDays(5).toString()))
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.infractions", hasSize(0)));
    }

    @Test
    void decoupeLHistoriqueEnPages() throws Exception {
        for (int i = 1; i <= 5; i++) {
            infraction("AA-11" + i + "-AA", null, gareA, null, MotifInfraction.STATIONNEMENT_EXPIRE,
                    maintenant.minusHours(i));
        }

        historique(get("/api/infractions").param("taille", "2"))
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.infractions", hasSize(2)))
                .andExpect(jsonPath("$.infractions[0].immatriculation").value("AA-111-AA"));
        historique(get("/api/infractions").param("taille", "2").param("page", "2"))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.infractions", hasSize(1)))
                .andExpect(jsonPath("$.infractions[0].immatriculation").value("AA-115-AA"));
    }

    @Test
    void regroupeLesInfractionsParZoneAvecLeDetailParMotif() throws Exception {
        infraction("AA-111-AA", null, gareA, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusHours(5));
        infraction("BB-222-BB", null, gareA, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusHours(1));
        infraction("CC-333-CC", null, gareA, null, MotifInfraction.AUCUN_STATIONNEMENT, maintenant.minusHours(2));
        infraction("DD-444-DD", null, mairieA, null, MotifInfraction.PLACE_NON_AUTORISEE, maintenant.minusDays(2));

        // Zones du parking de la gare : niveau -1 (B) puis niveau 0 (A) ; la zone B n'a aucune infraction.
        historique(get("/api/infractions/par-zone").param("parkingId", gare.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].zoneId").value(gareB.getId()))
                .andExpect(jsonPath("$[0].total").value(0))
                .andExpect(jsonPath("$[0].derniereInfraction").value(nullValue()))
                .andExpect(jsonPath("$[1].zoneId").value(gareA.getId()))
                .andExpect(jsonPath("$[1].zone").value("A"))
                .andExpect(jsonPath("$[1].parking").value("Parking Gare"))
                .andExpect(jsonPath("$[1].total").value(3))
                .andExpect(jsonPath("$[1].parMotif.STATIONNEMENT_EXPIRE").value(2))
                .andExpect(jsonPath("$[1].parMotif.AUCUN_STATIONNEMENT").value(1))
                .andExpect(jsonPath("$[1].parMotif.PLACE_NON_AUTORISEE").doesNotExist())
                .andExpect(jsonPath("$[1].derniereInfraction")
                        .value(containsString(maintenant.minusHours(1).toLocalDate().toString())));

        // Toutes les zones, limitées à la période : l'infraction de la mairie (il y a 2 jours) est hors période.
        String reponse = historique(get("/api/infractions/par-zone")
                .param("du", maintenant.minusDays(1).toLocalDate().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andReturn().getResponse().getContentAsString();
        List<Integer> totalMairie = JsonPath.read(reponse, "$[?(@.zoneId == " + mairieA.getId() + ")].total");
        List<Integer> totalGareA = JsonPath.read(reponse, "$[?(@.zoneId == " + gareA.getId() + ")].total");
        assertThat(totalMairie).containsExactly(0);
        assertThat(totalGareA).containsExactly(3);
    }

    @Test
    void refuseLesFiltresInvalides() throws Exception {
        historique(get("/api/infractions").param("zoneId", "999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ZONE_INCONNUE"));
        historique(get("/api/infractions/par-zone").param("parkingId", "999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARKING_INCONNU"));
        historique(get("/api/infractions").param("motif", "MAL_GARE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MOTIF_INVALIDE"));
        historique(get("/api/infractions").param("du", "12/10/2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DATE_INVALIDE"));
        historique(get("/api/infractions").param("du", "2026-10-12").param("au", "2026-10-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"));
        historique(get("/api/infractions").param("plaque", "AB-12"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLAQUE_INVALIDE"));
        historique(get("/api/infractions").param("taille", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PAGINATION_INVALIDE"));
    }

    @Test
    void reserveLHistoriqueAuxAgentsAuthentifies() throws Exception {
        infraction("AA-111-AA", null, gareA, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant);

        for (String route : new String[] {"/api/infractions", "/api/infractions/par-zone"}) {
            mockMvc.perform(get(route))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));

            String jetonConducteur = connecter("conducteur.infractions@example.com");
            mockMvc.perform(get(route).header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonConducteur))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ACCES_REFUSE"))
                    .andExpect(jsonPath("$.infractions").doesNotExist());
        }
    }

    @Test
    void laConsultationNEnregistreNiNeModifieRien() throws Exception {
        Infraction infraction = infraction("AA-111-AA", null, gareA, null, MotifInfraction.STATIONNEMENT_EXPIRE, maintenant);
        long avant = infractionRepository.count();

        historique(get("/api/infractions")).andExpect(status().isOk());
        historique(get("/api/infractions/par-zone")).andExpect(status().isOk());

        assertThat(infractionRepository.count()).isEqualTo(avant);
        assertThat(infractionRepository.findById(infraction.getId()).orElseThrow().getStatut())
                .isEqualTo(StatutInfraction.EMISE);
    }

    private ResultActions historique(MockHttpServletRequestBuilder requete) throws Exception {
        return mockMvc.perform(requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonAgent));
    }

    private Infraction infraction(String plaque, Vehicule vehicule, Zone zone, Place place, MotifInfraction motif,
                                  LocalDateTime date) {
        return infractionRepository.save(new Infraction(plaque, vehicule, zone, place, null, agent, motif, date));
    }

    private Place place(Zone zone, String numero) {
        return placeRepository.save(new Place(zone, numero, TypePlace.STANDARD, 5.0, 2.5, null));
    }

    private Utilisateur compte(String email, Role role, String prenom, String nom) {
        return utilisateurRepository.save(new Utilisateur(nom, prenom, email, passwordEncoder.encode(MOT_DE_PASSE), role));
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
