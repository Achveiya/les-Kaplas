package fr.kaplas.parkandsee;

import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReservationRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.service.PaiementService;
import fr.kaplas.parkandsee.service.ReservationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * US5 - Réservations d'exemple du jeu de données de démo (profil "seed"), pour que « Mes réservations » ne soit pas
 * vide : une réservation annulée et une réservation expirée de la conductrice de test.
 *
 * Aucune réservation en cours n'est créée : un conducteur n'en a qu'une à la fois, et celle de la démonstration doit
 * pouvoir être faite à l'écran. Les places de ces deux réservations sont donc libres.
 *
 * Chargé une fois l'application prête, après {@link DonneesDeTest} dont il réutilise la conductrice, le véhicule et
 * les places. Séparé de cette classe pour que les deux jeux de données évoluent sans se gêner.
 */
@Component
@Profile("seed")
public class DonneesDeTestReservations {

    private static final Logger log = LoggerFactory.getLogger(DonneesDeTestReservations.class);
    private static final String EMAIL_CONDUCTRICE = "camille.martin@example.com";

    private final ReservationRepository reservationRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final VehiculeRepository vehiculeRepository;
    private final PlaceRepository placeRepository;

    public DonneesDeTestReservations(ReservationRepository reservationRepository,
                                     UtilisateurRepository utilisateurRepository,
                                     VehiculeRepository vehiculeRepository, PlaceRepository placeRepository) {
        this.reservationRepository = reservationRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.vehiculeRepository = vehiculeRepository;
        this.placeRepository = placeRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void charger() {
        if (reservationRepository.count() > 0) {
            return;
        }
        Optional<Utilisateur> conductrice = utilisateurRepository.findByEmailIgnoreCase(EMAIL_CONDUCTRICE);
        Optional<Vehicule> vehicule = vehiculeRepository.findByImmatriculation(PaiementService.IMMATRICULATION_TEST);
        Optional<Place> placeGare = place("Parking Gare Centrale", "A08");
        Optional<Place> placeMairie = place("Parking Hôtel de Ville", "A10");
        if (conductrice.isEmpty() || vehicule.isEmpty() || placeGare.isEmpty() || placeMairie.isEmpty()) {
            return;
        }
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);

        // Hier : réservée pour 18 h 30, annulée une heure avant.
        LocalDateTime debutAnnulee = maintenant.minusDays(1).withHour(18).withMinute(30);
        Reservation annulee = reservation("RES-DEMQ7K2A", placeGare.get(), conductrice.get(), vehicule.get(),
                debutAnnulee, 120, debutAnnulee.minusHours(3));
        payee(annulee);
        annulee.annuler(debutAnnulee.minusHours(1));
        // Annulée plus de 30 minutes avant l'arrivée : remboursée en entier.
        annulee.rembourser(debutAnnulee.minusHours(1));
        reservationRepository.save(annulee);

        // Il y a trois jours : réservée pour 9 h, le conducteur ne s'est pas présenté.
        LocalDateTime debutExpiree = maintenant.minusDays(3).withHour(9).withMinute(0);
        Reservation expiree = reservation("RES-DEMX4P9B", placeMairie.get(), conductrice.get(), vehicule.get(),
                debutExpiree, 60, debutExpiree.minusHours(2));
        payee(expiree);
        // Pas de présentation : le montant payé est conservé, la place a été libérée.
        expiree.expirer(expiree.getLimitePresentation());
        reservationRepository.save(expiree);

        log.info("Données de test chargées : {} réservations d'exemple", reservationRepository.count());
    }

    private static Reservation reservation(String reference, Place place, Utilisateur utilisateur, Vehicule vehicule,
                                           LocalDateTime debut, int dureeMinutes, LocalDateTime creeLe) {
        return new Reservation(reference, place, utilisateur, vehicule, debut, debut.plusMinutes(dureeMinutes),
                debut.plusMinutes(ReservationService.DELAI_PRESENTATION_MINUTES), creeLe);
    }

    /** Le créneau payé à la réservation, comme le fait l'application. */
    private static void payee(Reservation reservation) {
        long minutes = java.time.Duration.between(reservation.getDebut(), reservation.getFin()).toMinutes();
        reservation.payer(PaiementService.calculerMontant(
                        reservation.getPlace().getZone().getParking().getTarifHoraire(), (int) minutes),
                fr.kaplas.parkandsee.domain.MoyenPaiement.CB, "SIM-DEMO-" + reservation.getReference().substring(4));
    }

    private Optional<Place> place(String parking, String numero) {
        return placeRepository.findAll().stream()
                .filter(place -> place.getNumero().equals(numero)
                        && place.getZone().getParking().getNom().equals(parking))
                .findFirst();
    }
}
