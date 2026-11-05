package fr.kaplas.parkandsee.web;

import com.jayway.jsonpath.JsonPath;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutReservation;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReservationRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.service.ExpirationReservations;
import fr.kaplas.parkandsee.service.PaiementService;
import fr.kaplas.parkandsee.service.ReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * US5 - Expiration automatique des réservations (SCRUM-61). Le traitement planifié est coupé pendant les tests :
 * ils l'appellent avec l'heure voulue, sans attendre. Chaque test est annulé à la fin (@Transactional).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExpirationReservationsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ExpirationReservations expiration;

    @Autowired
    private ApplicationContext contexte;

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

    private Parking parking;
    private Zone zone;
    private Vehicule vehicule;
    private Utilisateur ines;
    private String jetonInes;
    /** Heure de référence des tests, à la seconde. */
    private final LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

    @BeforeEach
    void preparerDonnees() throws Exception {
        parking = parkingRepository.save(new Parking("Parking Expiration", "1 rue E", 48.84, 2.55, new BigDecimal("2.00")));
        zone = zoneRepository.save(new Zone(parking, "A", "Zone A", 0));
        vehicule = vehiculeRepository.save(new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, null));
        jetonInes = jetonDUnNouveauCompte("ines.expiration@example.com");
        ines = utilisateurRepository.findByEmailIgnoreCase("ines.expiration@example.com").orElseThrow();
    }

    @Test
    void expireUneReservationNonHonoreeEtLibereSaPlace() throws Exception {
        Place place = placeReservee("A01");
        Reservation reservation = reservation(place, maintenant.minusMinutes(30)); // limite : il y a 15 min
        mockMvc.perform(get("/api/parkings/{id}", parking.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(0));

        assertThat(expiration.expirerEchues(maintenant)).isEqualTo(1);

        Reservation expiree = reservationRepository.findById(reservation.getId()).orElseThrow();
        assertThat(expiree.getStatut()).isEqualTo(StatutReservation.EXPIREE);
        // L'heure d'expiration est la limite de présentation, pas l'heure de passage du traitement.
        assertThat(expiree.getClotureeLe()).isEqualTo(reservation.getLimitePresentation());
        assertThat(statut(place)).isEqualTo(StatutPlace.LIBRE);
        // La place est de nouveau proposée par l'API de disponibilité...
        mockMvc.perform(get("/api/parkings/{id}", parking.getId())).andExpect(jsonPath("$.nbPlacesLibres").value(1));
        mockMvc.perform(get("/api/zones/{id}/places", zone.getId()).param("statut", "LIBRE"))
                .andExpect(jsonPath("$[0].numero").value("A01"));
        // ... et le conducteur la voit expirée, avec l'heure.
        mockMvc.perform(get("/api/reservations/{id}", reservation.getId()).header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonInes))
                .andExpect(jsonPath("$.statut").value("EXPIREE"))
                .andExpect(jsonPath("$.clotureeLe").value(containsString(reservation.getLimitePresentation().toString())));
    }

    @Test
    void neTouchePasUneReservationAvantSaLimite() {
        Place place = placeReservee("A01");
        // Créneau commencé il y a 14 min : la limite est dans une minute.
        Reservation reservation = reservation(place, maintenant.minusMinutes(14));

        assertThat(expiration.expirerEchues(maintenant)).isZero();

        assertThat(reservationRepository.findById(reservation.getId()).orElseThrow().getStatut())
                .isEqualTo(StatutReservation.CONFIRMEE);
        assertThat(statut(place)).isEqualTo(StatutPlace.RESERVEE);
    }

    @Test
    void expireALaLimiteExacteEtPasUneSecondeAvant() {
        Place place = placeReservee("A01");
        Reservation reservation = reservation(place, maintenant.minusMinutes(5));
        LocalDateTime limite = reservation.getLimitePresentation();

        assertThat(expiration.expirerEchues(limite.minusSeconds(1))).isZero();
        assertThat(statut(place)).isEqualTo(StatutPlace.RESERVEE);

        assertThat(expiration.expirerEchues(limite)).isEqualTo(1);
        assertThat(reservationRepository.findById(reservation.getId()).orElseThrow().getStatut())
                .isEqualTo(StatutReservation.EXPIREE);
        assertThat(statut(place)).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void neTouchePasUneReservationUtiliseeOuAnnulee() {
        // Utilisée : le conducteur a payé, la place est occupée.
        Place occupee = place("A01", StatutPlace.OCCUPEE);
        Reservation utilisee = reservation(occupee, maintenant.minusHours(2));
        Stationnement stationnement = stationnementRepository.save(new Stationnement(vehicule, occupee, ines,
                utilisee.getDebut(), utilisee.getFin()));
        utilisee.honorer(stationnement, utilisee.getDebut().plusMinutes(5));
        // Annulée : la place a déjà été libérée, puis prise par quelqu'un d'autre.
        Place reprise = place("A02", StatutPlace.OCCUPEE);
        Reservation annulee = reservation(reprise, maintenant.minusHours(2));
        annulee.annuler(annulee.getDebut().minusMinutes(10));

        assertThat(expiration.expirerEchues(maintenant)).isZero();

        assertThat(reservationRepository.findById(utilisee.getId()).orElseThrow().getStatut()).isEqualTo(StatutReservation.HONOREE);
        assertThat(reservationRepository.findById(annulee.getId()).orElseThrow().getStatut()).isEqualTo(StatutReservation.ANNULEE);
        assertThat(statut(occupee)).isEqualTo(StatutPlace.OCCUPEE);
        assertThat(statut(reprise)).isEqualTo(StatutPlace.OCCUPEE);
    }

    @Test
    void expireToutesLesReservationsEchuesEnUnPassage() {
        Place p1 = placeReservee("A01");
        Place p2 = placeReservee("A02");
        Place p3 = placeReservee("A03");
        Place p4 = placeReservee("A04");
        reservation(p1, maintenant.minusHours(3));
        reservation(p2, maintenant.minusMinutes(40));
        reservation(p3, maintenant.minusMinutes(16));
        reservation(p4, maintenant.plusHours(1)); // pas encore commencée

        assertThat(expiration.expirerEchues(maintenant)).isEqualTo(3);

        assertThat(statut(p1)).isEqualTo(StatutPlace.LIBRE);
        assertThat(statut(p2)).isEqualTo(StatutPlace.LIBRE);
        assertThat(statut(p3)).isEqualTo(StatutPlace.LIBRE);
        assertThat(statut(p4)).isEqualTo(StatutPlace.RESERVEE);
    }

    @Test
    void relancerLeTraitementNeRetoucheRien() {
        Place place = placeReservee("A01");
        Reservation reservation = reservation(place, maintenant.minusMinutes(30));
        assertThat(expiration.expirerEchues(maintenant)).isEqualTo(1);
        LocalDateTime clotureeLe = reservationRepository.findById(reservation.getId()).orElseThrow().getClotureeLe();

        // Un deuxième passage, plus tard : rien à faire.
        assertThat(expiration.expirerEchues(maintenant.plusMinutes(1))).isZero();
        assertThat(expiration.expirerEchues(maintenant.plusHours(1))).isZero();

        Reservation relue = reservationRepository.findById(reservation.getId()).orElseThrow();
        assertThat(relue.getStatut()).isEqualTo(StatutReservation.EXPIREE);
        assertThat(relue.getClotureeLe()).isEqualTo(clotureeLe);
        assertThat(statut(place)).isEqualTo(StatutPlace.LIBRE);
    }

    @Test
    void neRendPasLibreUnePlaceQuiNEstPlusReservee() {
        // Cas anormal : la place n'est plus "réservée" (mise hors service entre-temps). Elle garde son statut.
        Place place = place("A01", StatutPlace.HORS_SERVICE);
        Reservation reservation = reservation(place, maintenant.minusMinutes(30));

        assertThat(expiration.expirerEchues(maintenant)).isEqualTo(1);

        assertThat(reservationRepository.findById(reservation.getId()).orElseThrow().getStatut()).isEqualTo(StatutReservation.EXPIREE);
        assertThat(statut(place)).isEqualTo(StatutPlace.HORS_SERVICE);
    }

    @Test
    void apresExpirationLaPlaceSePaieEtSeReserveCommeUnePlaceLibre() throws Exception {
        Place place = placeReservee("A01");
        reservation(place, maintenant.minusMinutes(30));
        String jetonNoa = jetonDUnNouveauCompte("noa.expiration@example.com");
        expiration.expirerEchues(maintenant);

        // Un autre conducteur peut la réserver, et Inès peut faire une nouvelle réservation.
        mockMvc.perform(post("/api/reservations").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonNoa)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\": " + place.getId() + ", \"debut\": \""
                                + LocalDateTime.now().plusMinutes(30).truncatedTo(ChronoUnit.MINUTES) + "\", \"dureeMinutes\": 60, \"moyen\": \"CB\", \"numeroCarte\": \"4242 4242 4242 4242\"}"))
                .andExpect(status().isCreated());
        Place autre = place("A02", StatutPlace.LIBRE);
        mockMvc.perform(post("/api/reservations").header(HttpHeaders.AUTHORIZATION, "Bearer " + jetonInes)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\": " + autre.getId() + ", \"debut\": \""
                                + LocalDateTime.now().plusMinutes(30).truncatedTo(ChronoUnit.MINUTES) + "\", \"dureeMinutes\": 60, \"moyen\": \"CB\", \"numeroCarte\": \"4242 4242 4242 4242\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void unePlaceLibereeSePaieSansCompte() throws Exception {
        Place place = placeReservee("A01");
        reservation(place, maintenant.minusMinutes(30));
        expiration.expirerEchues(maintenant);

        mockMvc.perform(post("/api/paiements").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\": " + place.getId() + ", \"dureeMinutes\": 60, \"moyen\": \"CB\","
                                + " \"numeroCarte\": \"4242 4242 4242 4242\"}"))
                .andExpect(status().isCreated());
        assertThat(statut(place)).isEqualTo(StatutPlace.OCCUPEE);
    }

    @Test
    void leTraitementPlanifieEstCoupePendantLesTests() {
        // Aucune planification active : les tests appellent eux-mêmes le traitement, à l'heure voulue.
        assertThat(contexte.getBeanNamesForType(ScheduledAnnotationBeanPostProcessor.class)).isEmpty();
    }

    private Place placeReservee(String numero) {
        return place(numero, StatutPlace.RESERVEE);
    }

    private Place place(String numero, StatutPlace statut) {
        Place place = new Place(zone, numero, TypePlace.STANDARD, 5.0, 2.5, null);
        place.setStatut(statut);
        return placeRepository.save(place);
    }

    /** Une réservation confirmée d'Inès, d'une heure, qui commence à l'heure donnée. */
    private Reservation reservation(Place place, LocalDateTime debut) {
        return reservationRepository.save(new Reservation("RES-T" + place.getNumero() + "EXP", place, ines, vehicule,
                debut, debut.plusHours(1), debut.plusMinutes(ReservationService.DELAI_PRESENTATION_MINUTES),
                debut.minusHours(1)));
    }

    private StatutPlace statut(Place place) {
        return placeRepository.findById(place.getId()).orElseThrow().getStatut();
    }

    private String jetonDUnNouveauCompte(String email) throws Exception {
        String reponse = mockMvc.perform(post("/api/auth/inscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prenom\": \"Test\", \"nom\": \"Expiration\", \"email\": \"" + email
                                + "\", \"motDePasse\": \"un-mot-de-passe\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(reponse, "$.jeton");
    }
}
