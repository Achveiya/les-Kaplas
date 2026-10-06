package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Paiement;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutPaiement;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.TypePaiement;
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
import fr.kaplas.parkandsee.service.PaiementService;
import fr.kaplas.parkandsee.service.SimulateurPaiement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chaque test est annulé à la fin (@Transactional) : il ne laisse aucune donnée aux autres classes de test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class PaiementControllerTest {

    /** Les cartes de test, saisies avec des espaces comme sur l'écran de paiement. */
    private static final String CARTE_ACCEPTEE = "4242 4242 4242 4242";
    private static final String CARTE_REFUSEE = "4000 0000 0000 0002";
    private static final String CARTE_ERREUR_TECHNIQUE = "4000 0000 0000 0119";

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

    private Place placeLibre;
    private Place placeOccupee;

    @BeforeEach
    void preparerDonnees() {
        Parking parking = parkingRepository.save(
                new Parking("Parking Paiement", "1 rue P", 48.84, 2.55, new BigDecimal("2.40")));
        Zone zone = zoneRepository.save(new Zone(parking, "A", "Zone A", 0));
        placeLibre = placeRepository.save(new Place(zone, "A04", TypePlace.STANDARD, 5.0, 2.5, null));
        placeOccupee = new Place(zone, "A05", TypePlace.STANDARD, 5.0, 2.5, null);
        placeOccupee.setStatut(StatutPlace.OCCUPEE);
        placeRepository.save(placeOccupee);

        Utilisateur conducteur = utilisateurRepository.save(
                new Utilisateur("Test", "Paiement", "paiement.test@example.com", "{noop}x", Role.CONDUCTEUR));
        vehiculeRepository.save(new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, conducteur));
    }

    @Test
    void accepteLePaiementEtDemarreLeStationnement() throws Exception {
        // 2,40 EUR / h pendant 1 h 30 : le serveur doit trouver 3,60 EUR, quel que soit le montant envoyé.
        payer(placeLibre.getId(), 90, "CB", CARTE_ACCEPTEE, "\"montant\": 0.01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("INITIAL"))
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andExpect(jsonPath("$.montant").value(3.60))
                .andExpect(jsonPath("$.moyen").value("CB"))
                .andExpect(jsonPath("$.referenceTransaction").value(startsWith("SIMU-")))
                .andExpect(jsonPath("$.place").value("A04"))
                .andExpect(jsonPath("$.parking").value("Parking Paiement"))
                .andExpect(jsonPath("$.immatriculation").value(PaiementService.IMMATRICULATION_TEST))
                .andExpect(jsonPath("$.stationnementId").isNumber())
                .andExpect(jsonPath("$.finPrevue").exists());

        List<Paiement> paiements = paiementRepository.findAll();
        assertThat(paiements).hasSize(1);
        Paiement paiement = paiements.get(0);
        assertThat(paiement.getStatut()).isEqualTo(StatutPaiement.VALIDE);
        assertThat(paiement.getMontant()).isEqualByComparingTo("3.60");

        Stationnement stationnement = paiement.getStationnement();
        assertThat(stationnement.getStatut()).isEqualTo(StatutStationnement.EN_COURS);
        assertThat(stationnement.getPlace().getId()).isEqualTo(placeLibre.getId());
        assertThat(Duration.between(stationnement.getDebut(), stationnement.getFinPrevue())).isEqualTo(Duration.ofMinutes(90));
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.OCCUPEE);
    }

    @Test
    void accepteApplePaySansNumeroDeCarte() throws Exception {
        mockMvc.perform(post("/api/paiements").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\": " + placeLibre.getId() + ", \"dureeMinutes\": 60, \"moyen\": \"APPLE_PAY\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.montant").value(2.40))
                .andExpect(jsonPath("$.moyen").value("APPLE_PAY"));
    }

    @Test
    void refuseLaCarteInvalideAvecUnMotifSansRienEnregistrer() throws Exception {
        payer(placeLibre.getId(), 60, "CB", CARTE_REFUSEE)
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PAIEMENT_REFUSE"))
                .andExpect(jsonPath("$.message").value("La carte a été refusée par la banque."));

        verifierQueRienNEstEnregistre();
    }

    @Test
    void refuseUneCarteQuiNEstPasUneCarteDeTest() throws Exception {
        payer(placeLibre.getId(), 60, "CB", "5555 5555 5555 4444")
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PAIEMENT_REFUSE"));
        payer(placeLibre.getId(), 60, "CB", "abcd")
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.message").value("Le numéro de carte n'est pas valide."));
        mockMvc.perform(post("/api/paiements").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\": " + placeLibre.getId() + ", \"dureeMinutes\": 60, \"moyen\": \"CB\"}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.message").value("Le numéro de carte est manquant."));

        verifierQueRienNEstEnregistre();
    }

    @Test
    void signaleUneErreurTechniqueSansRienEnregistrer() throws Exception {
        payer(placeLibre.getId(), 60, "CB", CARTE_ERREUR_TECHNIQUE)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ERREUR_TECHNIQUE"))
                .andExpect(jsonPath("$.message").value(containsString("Aucun montant n'a été débité")));

        verifierQueRienNEstEnregistre();
    }

    @Test
    void refuseUnePlaceDejaPrise() throws Exception {
        payer(placeOccupee.getId(), 60, "CB", CARTE_ACCEPTEE).andExpect(status().isConflict());

        // Deux paiements de suite pour la même place : le second arrive trop tard.
        payer(placeLibre.getId(), 60, "CB", CARTE_ACCEPTEE).andExpect(status().isCreated());
        payer(placeLibre.getId(), 60, "CB", CARTE_ACCEPTEE).andExpect(status().isConflict());
        assertThat(paiementRepository.count()).isEqualTo(1);
    }

    @Test
    void renvoie404PourUnePlaceInconnueEt400PourUneRequeteInvalide() throws Exception {
        payer(999_999L, 60, "CB", CARTE_ACCEPTEE).andExpect(status().isNotFound());
        payer(placeLibre.getId(), 0, "CB", CARTE_ACCEPTEE).andExpect(status().isBadRequest());
        payer(placeLibre.getId(), 24 * 60 + 1, "CB", CARTE_ACCEPTEE).andExpect(status().isBadRequest());
        payer(placeLibre.getId(), 60, "CHEQUE", CARTE_ACCEPTEE).andExpect(status().isBadRequest());

        verifierQueRienNEstEnregistre();
    }

    @Test
    void renvoieLeRecuDUnPaiement() throws Exception {
        payer(placeLibre.getId(), 120, "CB", CARTE_ACCEPTEE).andExpect(status().isCreated());
        Long paiementId = paiementRepository.findAll().get(0).getId();

        mockMvc.perform(get("/api/paiements/{id}", paiementId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(paiementId))
                .andExpect(jsonPath("$.montant").value(4.80))
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andExpect(jsonPath("$.place").value("A04"))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.tarifHoraire").value(2.40))
                .andExpect(jsonPath("$.type").value("INITIAL"))
                .andExpect(jsonPath("$.periodeDebut").exists())
                .andExpect(jsonPath("$.periodeFin").exists())
                .andExpect(jsonPath("$.finPrevue").exists());

        mockMvc.perform(get("/api/paiements/{id}", 999_999)).andExpect(status().isNotFound());
    }

    @Test
    void neRenvoieNiNeJournaliseJamaisLeNumeroDeCarte(CapturedOutput sortie) throws Exception {
        for (String carte : new String[] {CARTE_ACCEPTEE, CARTE_REFUSEE, CARTE_ERREUR_TECHNIQUE, "5555 5555 5555 4444"}) {
            String chiffres = carte.replace(" ", "");
            payer(placeLibre.getId(), 60, "CB", carte)
                    .andExpect(content().string(not(containsString(carte))))
                    .andExpect(content().string(not(containsString(chiffres))));
            assertThat(sortie.getAll()).doesNotContain(carte).doesNotContain(chiffres);
        }
        // Requête invalide (durée hors bornes) : le numéro de carte n'est pas recopié non plus.
        payer(placeOccupee.getId(), 0, "CB", "4111 1111 1111 1111")
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("4111 1111"))))
                .andExpect(content().string(not(containsString("41111111"))));
        assertThat(sortie.getAll()).doesNotContain("4111 1111 1111 1111").doesNotContain("4111111111111111");

        Long paiementId = paiementRepository.findAll().get(0).getId();
        mockMvc.perform(get("/api/paiements/{id}", paiementId))
                .andExpect(content().string(not(containsString(CARTE_ACCEPTEE))))
                .andExpect(content().string(not(containsString(SimulateurPaiement.CARTE_ACCEPTEE))));
    }

    @Test
    void renvoieUnePlaceAvecSonParkingEtSonTarif() throws Exception {
        mockMvc.perform(get("/api/places/{id}", placeLibre.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(placeLibre.getId()))
                .andExpect(jsonPath("$.numero").value("A04"))
                .andExpect(jsonPath("$.type").value("STANDARD"))
                .andExpect(jsonPath("$.statut").value("LIBRE"))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.niveau").value(0))
                .andExpect(jsonPath("$.parking").value("Parking Paiement"))
                .andExpect(jsonPath("$.adresse").value("1 rue P"))
                .andExpect(jsonPath("$.tarifHoraire").value(2.40));

        mockMvc.perform(get("/api/places/{id}", placeOccupee.getId()))
                .andExpect(jsonPath("$.statut").value("OCCUPEE"));
        mockMvc.perform(get("/api/places/{id}", 999_999)).andExpect(status().isNotFound());
    }

    @Test
    void accepteLePaiementDUneProlongationEtRepousseLaFin() throws Exception {
        LocalDateTime finPrevue = LocalDateTime.now().plusMinutes(5).withNano(0);
        Stationnement stationnement = stationnementEnCours(finPrevue);

        // 2,40 EUR / h pendant 30 min : 1,20 EUR.
        prolonger(stationnement.getId(), 30, CARTE_ACCEPTEE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("PROLONGATION"))
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andExpect(jsonPath("$.montant").value(1.20))
                .andExpect(jsonPath("$.referenceTransaction").value(startsWith("SIMU-")))
                .andExpect(jsonPath("$.stationnementId").value(stationnement.getId()))
                .andExpect(jsonPath("$.place").value("A05"));

        assertThat(stationnementRepository.findById(stationnement.getId()).orElseThrow().getFinPrevue())
                .isEqualTo(finPrevue.plusMinutes(30));
        Paiement paiement = paiementRepository.findAll().get(0);
        assertThat(paiement.getType()).isEqualTo(TypePaiement.PROLONGATION);
        assertThat(paiement.getMontant()).isEqualByComparingTo("1.20");
        // La période payée va de l'ancienne fin à la nouvelle.
        assertThat(paiement.getPeriodeDebut()).isEqualTo(finPrevue);
        assertThat(paiement.getPeriodeFin()).isEqualTo(finPrevue.plusMinutes(30));
    }

    @Test
    void refuseLaProlongationQuandLaCarteEstRefuseeSansToucherALaFin() throws Exception {
        LocalDateTime finPrevue = LocalDateTime.now().plusMinutes(5).withNano(0);
        Stationnement stationnement = stationnementEnCours(finPrevue);

        prolonger(stationnement.getId(), 30, CARTE_REFUSEE)
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PAIEMENT_REFUSE"))
                .andExpect(jsonPath("$.message").value("La carte a été refusée par la banque."));

        assertThat(paiementRepository.count()).isZero();
        assertThat(stationnementRepository.findById(stationnement.getId()).orElseThrow().getFinPrevue()).isEqualTo(finPrevue);
    }

    @Test
    void signaleUneErreurTechniqueSurUneProlongationSansToucherALaFin() throws Exception {
        LocalDateTime finPrevue = LocalDateTime.now().plusMinutes(5).withNano(0);
        Stationnement stationnement = stationnementEnCours(finPrevue);

        prolonger(stationnement.getId(), 30, CARTE_ERREUR_TECHNIQUE)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("ERREUR_TECHNIQUE"));

        assertThat(paiementRepository.count()).isZero();
        assertThat(stationnementRepository.findById(stationnement.getId()).orElseThrow().getFinPrevue()).isEqualTo(finPrevue);
    }

    @Test
    void refuseDeProlongerUnStationnementExpireOuTermine() throws Exception {
        LocalDateTime finDepassee = LocalDateTime.now().minusMinutes(1).withNano(0);
        Stationnement expire = stationnementEnCours(finDepassee);
        prolonger(expire.getId(), 30, CARTE_ACCEPTEE).andExpect(status().isConflict());

        Stationnement termine = stationnementEnCours(LocalDateTime.now().plusMinutes(20));
        termine.setStatut(StatutStationnement.TERMINE);
        prolonger(termine.getId(), 30, CARTE_ACCEPTEE).andExpect(status().isConflict());

        assertThat(paiementRepository.count()).isZero();
        assertThat(stationnementRepository.findById(expire.getId()).orElseThrow().getFinPrevue()).isEqualTo(finDepassee);
    }

    @Test
    void refuseUneProlongationDeDureeInvalide() throws Exception {
        LocalDateTime finPrevue = LocalDateTime.now().plusMinutes(5).withNano(0);
        Stationnement stationnement = stationnementEnCours(finPrevue);

        prolonger(stationnement.getId(), 0, CARTE_ACCEPTEE).andExpect(status().isBadRequest());
        prolonger(stationnement.getId(), -30, CARTE_ACCEPTEE).andExpect(status().isBadRequest());
        prolonger(stationnement.getId(), 24 * 60 + 1, CARTE_ACCEPTEE).andExpect(status().isBadRequest());

        assertThat(paiementRepository.count()).isZero();
        assertThat(stationnementRepository.findById(stationnement.getId()).orElseThrow().getFinPrevue()).isEqualTo(finPrevue);
    }

    @Test
    void renvoie404Ou400PourUneProlongationMalAdressee() throws Exception {
        Stationnement stationnement = stationnementEnCours(LocalDateTime.now().plusMinutes(5));

        prolonger(999_999L, 30, CARTE_ACCEPTEE).andExpect(status().isNotFound());
        // Ni place ni stationnement, ou les deux à la fois.
        mockMvc.perform(post("/api/paiements").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dureeMinutes\": 30, \"moyen\": \"CB\", \"numeroCarte\": \"" + CARTE_ACCEPTEE + "\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/paiements").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\": " + placeLibre.getId() + ", \"stationnementId\": " + stationnement.getId()
                                + ", \"dureeMinutes\": 30, \"moyen\": \"CB\", \"numeroCarte\": \"" + CARTE_ACCEPTEE + "\"}"))
                .andExpect(status().isBadRequest());

        assertThat(paiementRepository.count()).isZero();
    }

    @Test
    void rattacheLePaiementEtLeStationnementAuCompteConnecte() throws Exception {
        String jeton = jetonDUnNouveauCompte("ines.bernard@example.com");
        Utilisateur ines = utilisateurRepository.findByEmailIgnoreCase("ines.bernard@example.com").orElseThrow();

        payerConnecte(jeton, corpsPlace(placeLibre.getId(), 60))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("VALIDE"))
                .andExpect(jsonPath("$.payeur").value("Inès B."));

        Paiement paiement = paiementRepository.findAll().get(0);
        assertThat(paiement.getUtilisateur().getId()).isEqualTo(ines.getId());
        assertThat(paiement.getStationnement().getUtilisateur().getId()).isEqualTo(ines.getId());
    }

    @Test
    void unPaiementSansJetonResteUnPaiementSansCompte() throws Exception {
        String reponse = payer(placeLibre.getId(), 60, "CB", CARTE_ACCEPTEE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payeur").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        // Le reçu d'un paiement sans compte ne change pas : il n'a pas de champ "payeur".
        assertThat(reponse).doesNotContain("payeur");

        Paiement paiement = paiementRepository.findAll().get(0);
        assertThat(paiement.getUtilisateur()).isNull();
        assertThat(paiement.getStationnement().getUtilisateur()).isNull();
    }

    @Test
    void refuseLePaiementAvecUnJetonInvalideSansRienEnregistrer() throws Exception {
        payerConnecte("jeton-inconnu", corpsPlace(placeLibre.getId(), 60))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
        verifierQueRienNEstEnregistre();

        // Un jeton fermé par une déconnexion est refusé de la même façon.
        String jeton = jetonDUnNouveauCompte("ines.bernard@example.com");
        mockMvc.perform(post("/api/auth/deconnexion").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(status().isNoContent());
        payerConnecte(jeton, corpsPlace(placeLibre.getId(), 60)).andExpect(status().isUnauthorized());
        verifierQueRienNEstEnregistre();
    }

    @Test
    void rattacheLaProlongationAuCompteConnecte() throws Exception {
        LocalDateTime finPrevue = LocalDateTime.now().plusMinutes(5).withNano(0);
        Stationnement stationnement = stationnementEnCours(finPrevue);
        Long conducteurDuStationnement = stationnement.getUtilisateur().getId();
        String jeton = jetonDUnNouveauCompte("ines.bernard@example.com");
        Utilisateur ines = utilisateurRepository.findByEmailIgnoreCase("ines.bernard@example.com").orElseThrow();

        payerConnecte(jeton, corpsProlongation(stationnement.getId(), 30))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("PROLONGATION"))
                .andExpect(jsonPath("$.payeur").value("Inès B."));

        Paiement paiement = paiementRepository.findAll().get(0);
        assertThat(paiement.getUtilisateur().getId()).isEqualTo(ines.getId());
        // La prolongation repousse la fin ; le stationnement reste celui du conducteur qui l'a démarré.
        Stationnement prolonge = stationnementRepository.findById(stationnement.getId()).orElseThrow();
        assertThat(prolonge.getFinPrevue()).isEqualTo(finPrevue.plusMinutes(30));
        assertThat(prolonge.getUtilisateur().getId()).isEqualTo(conducteurDuStationnement);
    }

    @Test
    void listeLesPaiementsDuCompteConnecteEtSeulementLesSiens() throws Exception {
        String jeton = jetonDUnNouveauCompte("ines.bernard@example.com");
        Place autrePlace = placeRepository.save(
                new Place(placeLibre.getZone(), "A06", TypePlace.STANDARD, 5.0, 2.5, null));
        payer(autrePlace.getId(), 60, "CB", CARTE_ACCEPTEE).andExpect(status().isCreated());
        payerConnecte(jeton, corpsPlace(placeLibre.getId(), 60)).andExpect(status().isCreated());
        Long stationnementId = paiementRepository.findAll().stream()
                .filter(paiement -> paiement.getUtilisateur() != null)
                .findFirst().orElseThrow().getStationnement().getId();
        payerConnecte(jeton, corpsProlongation(stationnementId, 30)).andExpect(status().isCreated());

        mockMvc.perform(get("/api/auth/moi/paiements").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("PROLONGATION"))
                .andExpect(jsonPath("$[1].type").value("INITIAL"))
                .andExpect(jsonPath("$[1].place").value("A04"))
                .andExpect(jsonPath("$[1].referenceTransaction").value(startsWith("SIMU-")));

        mockMvc.perform(get("/api/auth/moi/paiements"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void lesCartesDeTestSontCellesAnnonceesALEcran() {
        assertThat(CARTE_ACCEPTEE.replace(" ", "")).isEqualTo(SimulateurPaiement.CARTE_ACCEPTEE);
        assertThat(CARTE_REFUSEE.replace(" ", "")).isEqualTo(SimulateurPaiement.CARTE_REFUSEE);
        assertThat(CARTE_ERREUR_TECHNIQUE.replace(" ", "")).isEqualTo(SimulateurPaiement.CARTE_ERREUR_TECHNIQUE);
    }

    private ResultActions payer(Long placeId, int dureeMinutes, String moyen, String numeroCarte, String... champsEnPlus)
            throws Exception {
        String corps = "{\"placeId\": " + placeId + ", \"dureeMinutes\": " + dureeMinutes + ", \"moyen\": \"" + moyen
                + "\", \"numeroCarte\": \"" + numeroCarte + "\"" + (champsEnPlus.length > 0 ? ", " + champsEnPlus[0] : "") + "}";
        return mockMvc.perform(post("/api/paiements").contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private ResultActions prolonger(Long stationnementId, int dureeMinutes, String numeroCarte) throws Exception {
        String corps = "{\"stationnementId\": " + stationnementId + ", \"dureeMinutes\": " + dureeMinutes
                + ", \"moyen\": \"CB\", \"numeroCarte\": \"" + numeroCarte + "\"}";
        return mockMvc.perform(post("/api/paiements").contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    private static String corpsPlace(Long placeId, int dureeMinutes) {
        return "{\"placeId\": " + placeId + ", \"dureeMinutes\": " + dureeMinutes
                + ", \"moyen\": \"CB\", \"numeroCarte\": \"" + CARTE_ACCEPTEE + "\"}";
    }

    private static String corpsProlongation(Long stationnementId, int dureeMinutes) {
        return "{\"stationnementId\": " + stationnementId + ", \"dureeMinutes\": " + dureeMinutes
                + ", \"moyen\": \"CB\", \"numeroCarte\": \"" + CARTE_ACCEPTEE + "\"}";
    }

    /** Un paiement envoyé avec le jeton de session, comme le fait l'application pour un conducteur connecté. */
    private ResultActions payerConnecte(String jeton, String corps) throws Exception {
        return mockMvc.perform(post("/api/paiements").header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton)
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    /** Crée le compte d'Inès Bernard par l'API et renvoie le jeton de sa session. */
    private String jetonDUnNouveauCompte(String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prenom\": \"Inès\", \"nom\": \"Bernard\", \"email\": \"" + email
                                + "\", \"motDePasse\": \"un-mot-de-passe\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(reponse, "$.jeton");
    }

    /** Un stationnement du véhicule de test sur la place occupée, qui se termine à l'heure donnée. */
    private Stationnement stationnementEnCours(LocalDateTime finPrevue) {
        Vehicule vehicule = vehiculeRepository.findByImmatriculation(PaiementService.IMMATRICULATION_TEST).orElseThrow();
        return stationnementRepository.save(new Stationnement(vehicule, placeOccupee, vehicule.getProprietaire(),
                finPrevue.minusHours(1), finPrevue));
    }

    private void verifierQueRienNEstEnregistre() {
        assertThat(paiementRepository.count()).isZero();
        assertThat(stationnementRepository.count()).isZero();
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }
}
