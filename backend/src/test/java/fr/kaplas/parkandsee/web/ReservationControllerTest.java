package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.RegleAcces;
import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutReservation;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.RegleAccesRepository;
import fr.kaplas.parkandsee.repository.ReservationRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.service.NotificationService;
import fr.kaplas.parkandsee.service.PaiementService;
import fr.kaplas.parkandsee.service.ReservationService;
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
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chaque test est annulé à la fin (@Transactional) : il ne laisse aucune donnée aux autres classes de test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReservationControllerTest {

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
    private ReservationRepository reservationRepository;

    @Autowired
    private StationnementRepository stationnementRepository;

    @Autowired
     private RegleAccesRepository regleAccesRepository;

 

    /** SCRUM-23 - Remplacé dans ces tests : on vérifie l'appel, sans rien envoyer. */
    @MockBean
    private NotificationService notificationService;

    /** Le prestataire de paiement réel, observé : le remboursement doit lui être demandé (pas seulement noté). */
    @org.springframework.boot.test.mock.mockito.SpyBean
    private fr.kaplas.parkandsee.service.SimulateurPaiement prestataire;

    private Parking parking;
    private Zone zone;
    private Place placeLibre;
    private Place autrePlaceLibre;
    private Place placeOccupee;
    private Vehicule vehicule;
    private String jetonInes;
    private String jetonNoa;

    @BeforeEach
    void preparerDonnees() throws Exception {
        parking = parkingRepository.save(
                new Parking("Parking Réservation", "1 rue R", 48.84, 2.55, new BigDecimal("2.40")));
        zone = zoneRepository.save(new Zone(parking, "A", "Zone A", 0));
        placeLibre = placeRepository.save(new Place(zone, "A01", TypePlace.STANDARD, 5.0, 2.5, null));
        autrePlaceLibre = placeRepository.save(new Place(zone, "A02", TypePlace.STANDARD, 5.0, 2.5, null));
        placeOccupee = new Place(zone, "A03", TypePlace.STANDARD, 5.0, 2.5, null);
        placeOccupee.setStatut(StatutPlace.OCCUPEE);
        placeRepository.save(placeOccupee);
        vehicule = vehiculeRepository.save(new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, null));

        jetonInes = jetonDUnNouveauCompte("Inès", "ines.reservation@example.com");
        jetonNoa = jetonDUnNouveauCompte("Noa", "noa.reservation@example.com");
    }

    @Test
    void reserveUnePlaceLibreEtRenvoieLaConfirmation() throws Exception {
        LocalDateTime debut = dans(60);

        reserver(jetonInes, placeLibre.getId(), debut, 90)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.reference").value(matchesPattern("RES-[A-Z2-9]{8}")))
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"))
                .andExpect(jsonPath("$.debut").value(containsString(debut.toString())))
                .andExpect(jsonPath("$.fin").value(containsString(debut.plusMinutes(90).toString())))
                .andExpect(jsonPath("$.limitePresentation").value(containsString(
                        debut.plusMinutes(ReservationService.DELAI_PRESENTATION_MINUTES).toString())))
                .andExpect(jsonPath("$.place").value("A01"))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.parking").value("Parking Réservation"))
                // 2,40 EUR / h pendant 1 h 30 : montant indicatif, la réservation elle-même est gratuite.
                .andExpect(jsonPath("$.montantEstime").value(3.60))
                .andExpect(jsonPath("$.stationnementId").value(nullValue()));

        // La place passe au statut "réservée" et la réservation est enregistrée au nom du conducteur.
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.RESERVEE);
        Reservation reservation = reservationRepository.findAll().get(0);
        assertThat(reservation.getStatut()).isEqualTo(StatutReservation.CONFIRMEE);
        assertThat(reservation.getUtilisateur().getEmail()).isEqualTo("ines.reservation@example.com");
    }

    @Test
    void unePlaceReserveeNEstPlusProposeeAuxAutresConducteurs() throws Exception {
        mockMvc.perform(get("/api/parkings/{id}", parking.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(2));
        reserver(jetonInes, placeLibre.getId(), dans(30), 60).andExpect(status().isCreated());

        // Elle n'est plus comptée comme libre par l'API de disponibilité...
        mockMvc.perform(get("/api/parkings/{id}", parking.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(1));
        mockMvc.perform(get("/api/parkings/{id}/zones", parking.getId())).andExpect(jsonPath("$[0].nbPlacesLibres").value(1));
        mockMvc.perform(get("/api/zones/{id}/places", zone.getId()).param("statut", "LIBRE"))
                .andExpect(jsonPath("$[*].numero").value(contains("A02")));
        mockMvc.perform(get("/api/zones/{id}/places", zone.getId()))
                .andExpect(jsonPath("$[?(@.numero == 'A01')].statut").value(contains("RESERVEE")));

        // ... un autre conducteur ne peut ni la réserver, ni la payer, avec ou sans compte.
        reserver(jetonNoa, placeLibre.getId(), dans(30), 60)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_INDISPONIBLE"));
        payer(jetonNoa, placeLibre.getId()).andExpect(status().isConflict());
        payer(null, placeLibre.getId()).andExpect(status().isConflict());
        assertThat(stationnementRepository.count()).isZero();
        assertThat(reservationRepository.count()).isEqualTo(1);
    }

    @Test
    void refuseUnePlaceDejaPrise() throws Exception {
        reserver(jetonInes, placeOccupee.getId(), dans(30), 60)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_INDISPONIBLE"))
                .andExpect(jsonPath("$.message").value(containsString("plus disponible")));

        assertThat(reservationRepository.count()).isZero();
        assertThat(placeRepository.findById(placeOccupee.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.OCCUPEE);
    }

    @Test
    void refuseUnCreneauInvalideSansRienReserver() throws Exception {
        String[] corps = {
                corps(placeLibre.getId(), dans(-30).toString(), 60),                      // heure d'arrivée passée
                corps(placeLibre.getId(), dans(60 * ReservationService.AVANCE_MAX_HEURES + 60).toString(), 60), // trop tôt
                corps(placeLibre.getId(), dans(30).toString(), 10),                       // durée trop courte
                corps(placeLibre.getId(), dans(30).toString(), 25 * 60),                  // durée trop longue
                corps(placeLibre.getId(), "13/10/2026 18:30", 60),                        // format de date
                "{\"placeId\": " + placeLibre.getId() + ", \"dureeMinutes\": 60}",        // heure d'arrivée absente
                "{\"placeId\": " + placeLibre.getId() + ", \"debut\": \"" + dans(30) + "\"}" // durée absente
        };
        for (String requete : corps) {
            mockMvc.perform(avecJeton(post("/api/reservations"), jetonInes)
                            .contentType(MediaType.APPLICATION_JSON).content(requete))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("CRENEAU_INVALIDE"))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        assertThat(reservationRepository.count()).isZero();
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void refuseUnePlaceInconnueOuAbsente() throws Exception {
        reserver(jetonInes, 999_999L, dans(30), 60)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_INCONNUE"));
        mockMvc.perform(avecJeton(post("/api/reservations"), jetonInes).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"debut\": \"" + dans(30) + "\", \"dureeMinutes\": 60, \"moyen\": \"CB\", \"numeroCarte\": \"4242 4242 4242 4242\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLACE_REQUISE"));
    }

    @Test
    void exigeUneSessionPourToutesLesRoutes() throws Exception {
        String requete = corps(placeLibre.getId(), dans(30).toString(), 60);
        mockMvc.perform(post("/api/reservations").contentType(MediaType.APPLICATION_JSON).content(requete))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
        mockMvc.perform(avecJeton(post("/api/reservations"), "jeton-inconnu")
                        .contentType(MediaType.APPLICATION_JSON).content(requete))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservations/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/reservations/1")).andExpect(status().isUnauthorized());

        assertThat(reservationRepository.count()).isZero();
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void refuseLaReservationAUnCompteAgent() throws Exception {
        // Le compte créé par l'inscription est un compte conducteur : il devient agent pour ce test.
        Utilisateur agent = utilisateurRepository.findByEmailIgnoreCase("noa.reservation@example.com").orElseThrow();
        agent.setRole(Role.AGENT);
        utilisateurRepository.save(agent);

        reserver(jetonNoa, placeLibre.getId(), dans(30), 60)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RESERVE_AUX_CONDUCTEURS"))
                .andExpect(jsonPath("$.message").value(containsString("conducteur")));

        assertThat(reservationRepository.count()).isZero();
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void unConducteurNAQuUneReservationEnCours() throws Exception {
        reserver(jetonInes, placeLibre.getId(), dans(30), 60).andExpect(status().isCreated());

        reserver(jetonInes, autrePlaceLibre.getId(), dans(120), 60)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_EN_COURS"));
        assertThat(placeRepository.findById(autrePlaceLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void unConducteurNeVoitQueSesReservations() throws Exception {
        Long idInes = idDe(reserver(jetonInes, placeLibre.getId(), dans(30), 60));
        Long idNoa = idDe(reserver(jetonNoa, autrePlaceLibre.getId(), dans(45), 60));

        mockMvc.perform(avecJeton(get("/api/reservations"), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(idInes))
                .andExpect(jsonPath("$[0].place").value("A01"));
        mockMvc.perform(avecJeton(get("/api/reservations/{id}", idInes), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"));

        // La réservation d'un autre conducteur se comporte comme une réservation inexistante.
        mockMvc.perform(avecJeton(get("/api/reservations/{id}", idNoa), jetonInes))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_INCONNUE"));
        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", idNoa), jetonInes))
                .andExpect(status().isNotFound());
        assertThat(reservationRepository.findById(idNoa).orElseThrow().getStatut()).isEqualTo(StatutReservation.CONFIRMEE);
    }

    @Test
    void lAnnulationLibereLaPlace() throws Exception {
        Long id = idDe(reserver(jetonInes, placeLibre.getId(), dans(30), 60));

        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"));
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
        mockMvc.perform(get("/api/parkings/{id}", parking.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(2));

        // Une réservation annulée ne s'annule pas deux fois, et ne bloque plus le conducteur ni la place.
        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_CLOTUREE"));
        reserver(jetonNoa, placeLibre.getId(), dans(30), 60).andExpect(status().isCreated());
        reserver(jetonInes, autrePlaceLibre.getId(), dans(30), 60).andExpect(status().isCreated());
    }

    @Test
    void leCreneauSePaieALaReservation() throws Exception {
        // 1 h 30 à 2,40 EUR / h
        reserver(jetonInes, placeLibre.getId(), dans(120), 90)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.montantPaye").value(3.60))
                .andExpect(jsonPath("$.montantRembourse").value(nullValue()))
                .andExpect(jsonPath("$.annulationGratuiteJusqua").value(containsString(dans(90).toString())));
    }

    @Test
    void sansPaiementRienNEstReserve() throws Exception {
        mockMvc.perform(avecJeton(post("/api/reservations"), jetonInes).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\": " + placeLibre.getId() + ", \"debut\": \"" + dans(60) + "\", \"dureeMinutes\": 60}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PAIEMENT_REQUIS"));
        mockMvc.perform(avecJeton(post("/api/reservations"), jetonInes).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\": " + placeLibre.getId() + ", \"debut\": \"" + dans(60)
                                + "\", \"dureeMinutes\": 60, \"moyen\": \"CB\", \"numeroCarte\": \"4000 0000 0000 0002\"}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PAIEMENT_REFUSE"));
        assertThat(reservationRepository.count()).isZero();
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void uneAnnulationAssezTotEstRembourseeEnEntier() throws Exception {
        Long id = idDe(reserver(jetonInes, placeLibre.getId(), dans(120), 60));

        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"))
                .andExpect(jsonPath("$.montantRembourse").value(2.40))
                .andExpect(jsonPath("$.rembourseLe").isNotEmpty());
    }

    @Test
    void leRemboursementEstDemandeAuPrestataireSeulementSiLAnnulationEstAssezTot() throws Exception {
        Long tot = idDe(reserver(jetonInes, placeLibre.getId(), dans(120), 60));
        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", tot), jetonInes)).andExpect(status().isOk());
        verify(prestataire, org.mockito.Mockito.times(1)).rembourser(org.mockito.ArgumentMatchers.anyString());

        Long tard = idDe(reserver(jetonNoa, autrePlaceLibre.getId(), dans(20), 60));
        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", tard), jetonNoa)).andExpect(status().isOk());
        verify(prestataire, org.mockito.Mockito.times(1)).rembourser(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void laDureeVaDe30MinutesA24HeuresBornesComprises() throws Exception {
        reserver(jetonInes, placeLibre.getId(), dans(60), 29).andExpect(status().isBadRequest());
        reserver(jetonInes, placeLibre.getId(), dans(60), 1441).andExpect(status().isBadRequest());
        reserver(jetonInes, placeLibre.getId(), dans(60), 30).andExpect(status().isCreated());
        reserver(jetonNoa, autrePlaceLibre.getId(), dans(60), 1440).andExpect(status().isCreated());
    }

    @Test
    void uneAnnulationTardiveNEstPasRemboursee() throws Exception {
        // Arrivée dans 20 min : le délai d'annulation remboursée (30 min avant) est passé.
        Long id = idDe(reserver(jetonInes, placeLibre.getId(), dans(20), 60));

        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"))
                .andExpect(jsonPath("$.montantPaye").value(2.40))
                .andExpect(jsonPath("$.montantRembourse").value(nullValue()));
        // La place est quand même libérée pour les autres.
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void aLArriveeLeStationnementCouvreLeCreneauSansRepayer() throws Exception {
        LocalDateTime debut = dans(0);
        Long id = idDe(reserver(jetonInes, placeLibre.getId(), debut, 60));

        // Payer une seconde fois est refusé : la réservation est déjà payée.
        payer(jetonInes, placeLibre.getId()).andExpect(status().isConflict());

        mockMvc.perform(avecJeton(post("/api/reservations/{id}/arrivee", id), jetonInes))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.place").value("A01"))
                .andExpect(jsonPath("$.montant").value(2.40))
                .andExpect(jsonPath("$.finPrevue").value(containsString(debut.plusMinutes(60).toString())));

        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.OCCUPEE);
        mockMvc.perform(avecJeton(get("/api/reservations/{id}", id), jetonInes))
                .andExpect(jsonPath("$.statut").value("HONOREE"))
                .andExpect(jsonPath("$.stationnementId").isNumber());
        // Une réservation utilisée ne s'annule plus, et l'arrivée ne se signale qu'une fois.
        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_CLOTUREE"));
        mockMvc.perform(avecJeton(post("/api/reservations/{id}/arrivee", id), jetonInes))
                .andExpect(status().isConflict());
    }

    @Test
    void lArriveeNeSeSignalePasTropTotNiPourLaReservationDUnAutre() throws Exception {
        Long id = idDe(reserver(jetonInes, placeLibre.getId(), dans(120), 60));

        mockMvc.perform(avecJeton(post("/api/reservations/{id}/arrivee", id), jetonInes))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ARRIVEE_TROP_TOT"));
        mockMvc.perform(avecJeton(post("/api/reservations/{id}/arrivee", id), jetonNoa))
                .andExpect(status().isNotFound());
        assertThat(stationnementRepository.count()).isZero();
    }

    @Test
    void uneReservationDontLaLimiteEstPasseeEstExpiree() throws Exception {
        // Créneau commencé il y a une heure : la limite de présentation (15 min après) est passée.
        Long id = reservationEchue(placeLibre, "ines.reservation@example.com").getId();

        mockMvc.perform(avecJeton(get("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EXPIREE"));
        // Elle ne s'annule plus et ne donne plus le droit de payer la place...
        mockMvc.perform(avecJeton(delete("/api/reservations/{id}", id), jetonInes))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_CLOTUREE"));
        payer(jetonInes, placeLibre.getId()).andExpect(status().isConflict());
        // ... et n'empêche pas le conducteur de réserver à nouveau.
        reserver(jetonInes, autrePlaceLibre.getId(), dans(30), 60).andExpect(status().isCreated());
    }

    @Test
    void notificationDeclencheeALaReservationEtEchecNEmpechePasLaReservation() throws Exception {
        // Given : le service de notification lève une exception lors de l'envoi
        doThrow(new RuntimeException("Serveur e-mail indisponible"))
                .when(notificationService)
                .envoyerConfirmationReservation(any());

        LocalDateTime debut = dans(60);

        // When & Then : la réservation réussit quand même (201 CREATED)
        reserver(jetonInes, placeLibre.getId(), debut, 90)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("CONFIRMEE"))
                .andExpect(jsonPath("$.reference").exists());

        // Vérification : l'envoi de la notification a bien été tenté
        verify(notificationService).envoyerConfirmationReservation(any());
    }

    @Test
    void bloqueReservationSiRegleAccesNonRespectee() throws Exception {
        // Given : Une règle interdisant la zone aux voitures (ex: réservé aux vélos/motos)
        RegleAcces regle = new RegleAcces(zone, TypeVehicule.MOTO, null, null, null);
        regleAccesRepository.save(regle);

        // When & Then : Tenter de réserver avec une voiture renvoie un conflit/interdiction
        reserver(jetonInes, placeLibre.getId(), dans(60), 90)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"));
        assertThat(placeRepository.findById(placeLibre.getId()).orElseThrow().getStatut()).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void laListeBlancheDerogeALaRegleDeType() throws Exception {
        // Zone réservée aux motos, mais la plaque du véhicule de test est sur la liste blanche de la règle
        regleAccesRepository.save(new RegleAcces(zone, TypeVehicule.MOTO, null, null,
                new java.util.ArrayList<>(java.util.List.of(PaiementService.IMMATRICULATION_TEST))));

        reserver(jetonInes, placeLibre.getId(), dans(60), 90).andExpect(status().isCreated());
    }

    @Test
    void uneRegleListeBlancheSeuleReserveLaZoneAuxInscrits() throws Exception {
        regleAccesRepository.save(new RegleAcces(zone, null, null, null,
                new java.util.ArrayList<>(java.util.List.of("ines.reservation@example.com"))));

        reserver(jetonNoa, placeLibre.getId(), dans(60), 90)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"));
        reserver(jetonInes, placeLibre.getId(), dans(60), 90).andExpect(status().isCreated());
    }

    @Test
    void laPlageHoraireSeVerifieSurLeDebutDuCreneauEtNonSurLHeureDeLaDemande() throws Exception {
        LocalDateTime debut = dans(120);
        java.time.LocalTime heure = debut.toLocalTime();
        // Plage qui couvre le début du créneau mais pas l'heure actuelle (elle peut passer minuit)
        regleAccesRepository.save(new RegleAcces(zone, null, heure.minusMinutes(5), heure.plusMinutes(5), null));

        reserver(jetonInes, placeLibre.getId(), debut, 60).andExpect(status().isCreated());
    }

    @Test
    void refuseUnCreneauHorsDeLaPlageHoraire() throws Exception {
        LocalDateTime debut = dans(60);
        java.time.LocalTime heure = debut.toLocalTime();
        regleAccesRepository.save(new RegleAcces(zone, null, heure.plusMinutes(10), heure.plusMinutes(20), null));

        reserver(jetonInes, placeLibre.getId(), debut, 60)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"));
    }

    @Test
    void uneRegleDesactiveeNeBloquePlus() throws Exception {
        RegleAcces regle = new RegleAcces(zone, TypeVehicule.MOTO, null, null, null);
        regle.setActive(false);
        regleAccesRepository.save(regle);

        reserver(jetonInes, placeLibre.getId(), dans(60), 90).andExpect(status().isCreated());
    }

    /** Une réservation confirmée dont la limite de présentation est dépassée, sur une place restée "réservée". */
    private Reservation reservationEchue(Place place, String email) {
        Utilisateur utilisateur = utilisateurRepository.findByEmailIgnoreCase(email).orElseThrow();
        LocalDateTime debut = dans(-60);
        place.setStatut(StatutPlace.RESERVEE);
        placeRepository.save(place);
        return reservationRepository.save(new Reservation("RES-ECHUE234", place, utilisateur, vehicule, debut,
                debut.plusMinutes(60), debut.plusMinutes(ReservationService.DELAI_PRESENTATION_MINUTES),
                debut.minusMinutes(30)));
    }

    /** L'heure courante décalée de quelques minutes, à la minute près (comme l'envoie l'écran). */
    private static LocalDateTime dans(int minutes) {
        return LocalDateTime.now().plusMinutes(minutes).truncatedTo(ChronoUnit.MINUTES);
    }

    private static String corps(Long placeId, String debut, int dureeMinutes) {
        return "{\"placeId\": " + placeId + ", \"debut\": \"" + debut + "\", \"dureeMinutes\": " + dureeMinutes + ", \"moyen\": \"CB\", \"numeroCarte\": \"4242 4242 4242 4242\"}";
    }

    private ResultActions reserver(String jeton, Long placeId, LocalDateTime debut, int dureeMinutes) throws Exception {
        return mockMvc.perform(avecJeton(post("/api/reservations"), jeton)
                .contentType(MediaType.APPLICATION_JSON).content(corps(placeId, debut.toString(), dureeMinutes)));
    }

    /** Le paiement d'une heure de stationnement sur la place, avec la carte de test acceptée ; sans jeton si null. */
    private ResultActions payer(String jeton, Long placeId) throws Exception {
        MockHttpServletRequestBuilder requete = post("/api/paiements").contentType(MediaType.APPLICATION_JSON)
                .content("{\"placeId\": " + placeId + ", \"dureeMinutes\": 60, \"moyen\": \"CB\","
                        + " \"numeroCarte\": \"4242 4242 4242 4242\"}");
        return mockMvc.perform(jeton == null ? requete : avecJeton(requete, jeton));
    }

    private static MockHttpServletRequestBuilder avecJeton(MockHttpServletRequestBuilder requete, String jeton) {
        return requete.header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
    }

    private static Long idDe(ResultActions reponse) throws Exception {
        String corps = reponse.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corps, "$.id")).longValue();
    }

    /** Crée un compte conducteur par l'API et renvoie le jeton de sa session. */
    private String jetonDUnNouveauCompte(String prenom, String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prenom\": \"" + prenom + "\", \"nom\": \"Test\", \"email\": \"" + email
                                + "\", \"motDePasse\": \"un-mot-de-passe\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(reponse, "$.jeton");
    }
}
