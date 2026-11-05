package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.ChangementStatutPlace;
import fr.kaplas.parkandsee.domain.MoyenPaiement;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.ReleveOccupation;
import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ChangementStatutPlaceRepository;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReleveOccupationRepository;
import fr.kaplas.parkandsee.repository.ReservationRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.web.dto.PaiementRequete;
import fr.kaplas.parkandsee.web.dto.ReservationDto;
import fr.kaplas.parkandsee.web.dto.ReservationRequete;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * US12 - Historisation des données d'occupation (SCRUM-66) : relevé de chaque zone à intervalle régulier et
 * enregistrement de chaque changement de statut d'une place. Le traitement planifié est coupé pendant les tests : ils
 * l'appellent avec l'heure voulue. Chaque test est annulé à la fin (@Transactional).
 */
@SpringBootTest
@Transactional
class HistorisationOccupationTest {

    private static final LocalDate JOUR = LocalDate.of(2026, 3, 10);

    @Autowired
    private HistorisationOccupation historisation;

    @Autowired
    private OccupationService occupationService;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private PaiementService paiementService;

    @Autowired
    private ExpirationReservations expiration;

    @Autowired
    private Environment environnement;

    @Autowired
    private ParkingRepository parkingRepository;

    @Autowired
    private ZoneRepository zoneRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private ReleveOccupationRepository releveRepository;

    @Autowired
    private ChangementStatutPlaceRepository changementRepository;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private VehiculeRepository vehiculeRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    /** SCRUM-23 - Remplacé dans ces tests : aucune confirmation de réservation n'est envoyée. */
    @MockBean
    private NotificationService notificationService;

    private Zone gareA;
    private Zone gareB;
    private Zone mairieA;
    private List<Place> placesA;
    private List<Place> placesB;

    @BeforeEach
    void preparerDonnees() {
        Parking gare = parkingRepository.save(new Parking("Parking Gare", "1 rue G", 48.84, 2.55, new BigDecimal("2.00")));
        Parking mairie = parkingRepository.save(new Parking("Parking Mairie", "2 rue M", 48.85, 2.55, new BigDecimal("1.80")));
        gareA = zoneRepository.save(new Zone(gare, "A", "Niveau 0 - Zone A", 0));
        gareB = zoneRepository.save(new Zone(gare, "B", "Niveau -1 - Zone B", -1));
        mairieA = zoneRepository.save(new Zone(mairie, "A", "Niveau 0 - Zone A", 0));
        placesA = List.of(place(gareA, "A01"), place(gareA, "A02"), place(gareA, "A03"), place(gareA, "A04"));
        placesB = List.of(place(gareB, "B01"), place(gareB, "B02"), place(gareB, "B03"), place(gareB, "B04"));
        statuts(placesB, StatutPlace.LIBRE, StatutPlace.LIBRE, StatutPlace.LIBRE, StatutPlace.HORS_SERVICE);
    }

    @Test
    void historiseLOccupationDeChaqueZoneSansDoublon() {
        statuts(placesA, StatutPlace.OCCUPEE, StatutPlace.RESERVEE, StatutPlace.LIBRE, StatutPlace.LIBRE);

        assertThat(historisation.historiser(JOUR.atTime(8, 0, 42))).isEqualTo(3);
        // Même minute : le passage a déjà eu lieu.
        assertThat(historisation.historiser(JOUR.atTime(8, 0, 55))).isZero();

        List<ReleveOccupation> releves = releveRepository.findAll();
        assertThat(releves).hasSize(3).allSatisfy(r -> assertThat(r.getDateReleve()).isEqualTo(JOUR.atTime(8, 0)));
        ReleveOccupation zoneA = releveDe(releves, gareA);
        assertThat(zoneA.getPlaces()).isEqualTo(4);
        assertThat(zoneA.getLibres()).isEqualTo(2);
        assertThat(zoneA.getOccupees()).isEqualTo(1);
        assertThat(zoneA.getReservees()).isEqualTo(1);
        ReleveOccupation zoneB = releveDe(releves, gareB);
        assertThat(zoneB.getHorsService()).isEqualTo(1);
        assertThat(zoneB.getLibres()).isEqualTo(3);
    }

    @Test
    void uneZoneSansPlaceEstReleveeAZero() {
        historisation.historiser(JOUR.atTime(8, 0));

        ReleveOccupation zoneVide = releveDe(releveRepository.findAll(), mairieA);
        assertThat(zoneVide.getPlaces()).isZero();
        assertThat(zoneVide.getLibres()).isZero();
        assertThat(zoneVide.getOccupees()).isZero();
    }

    @Test
    void chaquePassageAjouteUnReleveEtGardeLesPrecedents() {
        historisation.historiser(JOUR.atTime(8, 0));
        statuts(placesA, StatutPlace.OCCUPEE, StatutPlace.OCCUPEE, StatutPlace.OCCUPEE, StatutPlace.LIBRE);
        historisation.historiser(JOUR.atTime(8, 15));

        List<ReleveOccupation> zoneA = releveRepository.findAll().stream()
                .filter(r -> r.getZone().getId().equals(gareA.getId())).toList();
        assertThat(zoneA).extracting(ReleveOccupation::getDateReleve, ReleveOccupation::getOccupees)
                .containsExactlyInAnyOrder(tuple(JOUR.atTime(8, 0), 0), tuple(JOUR.atTime(8, 15), 3));
    }

    @Test
    void leReleveEstPlanifieTousLesQuartsDHeure() throws Exception {
        Scheduled planification = HistorisationOccupation.class.getMethod("historiser").getAnnotation(Scheduled.class);
        assertThat(planification).isNotNull();

        CronExpression cron = CronExpression.parse(environnement.resolvePlaceholders(planification.cron()));
        List<LocalDateTime> passages = new ArrayList<>();
        LocalDateTime suivant = JOUR.atTime(7, 52, 10);
        for (int i = 0; i < 5; i++) {
            suivant = cron.next(suivant);
            passages.add(suivant);
        }
        assertThat(passages).containsExactly(JOUR.atTime(8, 0), JOUR.atTime(8, 15), JOUR.atTime(8, 30),
                JOUR.atTime(8, 45), JOUR.atTime(9, 0));
    }

    @Test
    void uneErreurDHistorisationEstJournaliseeSansArreterLeTraitement() {
        OccupationService enPanne = mock(OccupationService.class);
        when(enPanne.historiser(any())).thenThrow(new IllegalStateException("base indisponible")).thenReturn(2);
        HistorisationOccupation traitement = new HistorisationOccupation(enPanne);

        // Le passage en erreur ne lève rien : le serveur continue, le passage suivant a lieu.
        assertThat(traitement.historiser(JOUR.atTime(8, 0))).isZero();
        assertThat(traitement.historiser(JOUR.atTime(8, 15))).isEqualTo(2);
    }

    @Test
    void enregistreChaqueChangementDeStatutDUnePlace() {
        Place place = placesA.get(0);
        occupationService.changerStatut(place, StatutPlace.OCCUPEE, JOUR.atTime(8, 0, 12, 500));
        // Même statut : rien n'est enregistré.
        occupationService.changerStatut(place, StatutPlace.OCCUPEE, JOUR.atTime(8, 5));
        occupationService.changerStatut(place, StatutPlace.LIBRE, JOUR.atTime(9, 0));

        assertThat(place.getStatut()).isEqualTo(StatutPlace.LIBRE);
        assertThat(changementRepository.findAll())
                .extracting(ChangementStatutPlace::getDateChangement, ChangementStatutPlace::getStatut)
                .containsExactly(
                        tuple(JOUR.atTime(8, 0, 12), StatutPlace.OCCUPEE),
                        tuple(JOUR.atTime(9, 0), StatutPlace.LIBRE));
    }

    @Test
    void laReservationLAnnulationEtLePaiementSontHistorises() {
        vehiculeRepository.save(new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, null));
        Utilisateur conducteur = utilisateurRepository.save(
                new Utilisateur("Test", "Ines", "ines.historique@example.com", "$2a$non-utilise", Role.CONDUCTEUR));
        Place reservee = placesA.get(0);
        Place payee = placesA.get(1);
        LocalDateTime avant = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);

        String debut = LocalDateTime.now().plusHours(1).truncatedTo(ChronoUnit.MINUTES).toString();
        ReservationDto reservation = reservationService.reserver(
                new ReservationRequete(reservee.getId(), debut, 60, MoyenPaiement.APPLE_PAY, null), conducteur.getId());
        reservationService.annuler(reservation.id(), conducteur.getId());
        paiementService.payer(new PaiementRequete(payee.getId(), null, 60, MoyenPaiement.APPLE_PAY, null), null);

        assertThat(changementsDe(reservee)).extracting(ChangementStatutPlace::getStatut)
                .containsExactly(StatutPlace.RESERVEE, StatutPlace.LIBRE);
        assertThat(changementsDe(payee)).extracting(ChangementStatutPlace::getStatut)
                .containsExactly(StatutPlace.OCCUPEE);
        assertThat(changementRepository.findAll()).allSatisfy(changement ->
                assertThat(Duration.between(avant, changement.getDateChangement()).abs()).isLessThan(Duration.ofMinutes(1)));
    }

    @Test
    void lExpirationDUneReservationEstHistoriseeALaLimiteDePresentation() {
        Vehicule vehicule = vehiculeRepository.save(
                new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, null));
        Utilisateur conducteur = utilisateurRepository.save(
                new Utilisateur("Test", "Noa", "noa.historique@example.com", "$2a$non-utilise", Role.CONDUCTEUR));
        Place place = placesA.get(0);
        place.setStatut(StatutPlace.RESERVEE);
        placeRepository.save(place);
        LocalDateTime debut = LocalDateTime.now().minusMinutes(30).truncatedTo(ChronoUnit.SECONDS);
        Reservation reservation = reservationRepository.save(new Reservation("RES-THISTO01", place, conducteur, vehicule,
                debut, debut.plusHours(1), debut.plusMinutes(ReservationService.DELAI_PRESENTATION_MINUTES),
                debut.minusHours(1)));

        assertThat(expiration.expirerEchues(LocalDateTime.now())).isEqualTo(1);

        assertThat(changementsDe(place))
                .extracting(ChangementStatutPlace::getDateChangement, ChangementStatutPlace::getStatut)
                .containsExactly(tuple(reservation.getLimitePresentation(), StatutPlace.LIBRE));
    }

    private List<ChangementStatutPlace> changementsDe(Place place) {
        return changementRepository.findAll().stream()
                .filter(changement -> changement.getPlace().getId().equals(place.getId()))
                .toList();
    }

    private static ReleveOccupation releveDe(List<ReleveOccupation> releves, Zone zone) {
        return releves.stream().filter(r -> r.getZone().getId().equals(zone.getId())).findFirst().orElseThrow();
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
}
