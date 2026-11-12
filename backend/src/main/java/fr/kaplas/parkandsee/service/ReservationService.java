package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutReservation;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.AllocationPlaceRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReservationRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.web.dto.ReservationDto;
import fr.kaplas.parkandsee.web.dto.ReservationRequete;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * US5 - Réservation d'une place à l'avance (SCRUM-59).
 *
 * Réserver fait passer la place au statut "réservée" : elle n'est plus comptée comme libre par l'API de
 * disponibilité et ne peut plus être payée par un autre conducteur. Le conducteur qui a réservé est attendu jusqu'à
 * la limite de présentation ({@link #DELAI_PRESENTATION_MINUTES} minutes après le début du créneau) : il se présente
 * en signalant son arrivée, ce qui démarre le stationnement jusqu'à la fin du créneau et honore la réservation.
 *
 * Le créneau se paie à la réservation (paiement simulé). Annulée au plus tard {@link #DELAI_ANNULATION_GRATUITE_MINUTES}
 * minutes avant l'arrivée, la réservation est remboursée en entier ; annulée plus tard, ou non honorée, le montant
 * est conservé. Une place bloquée pour un conducteur qui ne vient pas ne fait donc plus perdre d'argent au parking.
 *
 * Une réservation non honorée expire à la limite de présentation : le traitement planifié
 * {@link ExpirationReservations} la passe à "expirée" et libère sa place (SCRUM-61).
 *
 * Verrouillage : toute opération qui change le statut d'une place réservée (réserver, annuler, expirer, payer)
 * verrouille d'abord la place. Deux opérations sur la même place se suivent donc au lieu de se croiser : par
 * exemple, le paiement d'un conducteur juste avant la limite et le traitement d'expiration juste après.
 */
@Service
@Transactional(readOnly = true)
public class ReservationService {

    /** Annulation remboursée jusqu'à ce nombre de minutes avant l'heure d'arrivée. */
    public static final int DELAI_ANNULATION_GRATUITE_MINUTES = 30;
    /** Le conducteur peut signaler son arrivée jusqu'à ce nombre de minutes avant le début du créneau. */
    public static final int ARRIVEE_ANTICIPEE_MINUTES = 15;
    /** Délai laissé au conducteur pour se présenter après le début de son créneau. */
    public static final int DELAI_PRESENTATION_MINUTES = 15;
    /** Une place se réserve au plus ce nombre d'heures à l'avance : elle est bloquée dès la réservation. */
    public static final int AVANCE_MAX_HEURES = 24;
    public static final int DUREE_MIN_MINUTES = 30;
    public static final int DUREE_MAX_MINUTES = 24 * 60;
    /** Tolérance sur l'heure d'arrivée : un créneau qui commence "maintenant" reste valide le temps de l'envoi. */
    static final int TOLERANCE_MINUTES = 5;

    private static final String ALPHABET_REFERENCE = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    private final ReservationRepository reservationRepository;
    private final PlaceRepository placeRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final VehiculeRepository vehiculeRepository;
    private final AllocationPlaceRepository allocationRepository;
    private final NotificationService notificationService;
    private final OccupationService occupationService;
    private final SecureRandom aleatoire = new SecureRandom();
    private final RegleAccesService regleAccesService;
    private final SimulateurPaiement simulateurPaiement;

    public ReservationService(ReservationRepository reservationRepository, PlaceRepository placeRepository,
                              UtilisateurRepository utilisateurRepository, VehiculeRepository vehiculeRepository,
                              AllocationPlaceRepository allocationRepository,
                              NotificationService notificationService, RegleAccesService regleAccesService,
                              OccupationService occupationService, SimulateurPaiement simulateurPaiement) {
        this.reservationRepository = reservationRepository;
        this.placeRepository = placeRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.vehiculeRepository = vehiculeRepository;
        this.allocationRepository = allocationRepository;
        this.notificationService = notificationService;
        this.regleAccesService = regleAccesService;
        this.occupationService = occupationService;
        this.simulateurPaiement = simulateurPaiement;
    }

    /**
     * Réserve la place pour le conducteur connecté et renvoie la confirmation.
     * 400 créneau invalide ; 403 compte agent ou gestionnaire ; 404 place inconnue ; 409 place indisponible, ou
     * réservation déjà en cours.
     */
    @Transactional
    public ReservationDto reserver(ReservationRequete requete, Long utilisateurId) {
        LocalDateTime maintenant = LocalDateTime.now();
        Utilisateur utilisateur = utilisateurRepository.findById(utilisateurId).orElseThrow();
        if (utilisateur.getRole() != Role.CONDUCTEUR) {
            throw new ReservationException(HttpStatus.FORBIDDEN, "RESERVE_AUX_CONDUCTEURS",
                    "La réservation d'une place est réservée aux comptes conducteur.");
        }
        if (requete.placeId() == null) {
            throw new ReservationException(HttpStatus.BAD_REQUEST, "PLACE_REQUISE", "Indiquez la place à réserver.");
        }
        LocalDateTime debut = lireDebut(requete.debut(), maintenant);
        int duree = lireDuree(requete.dureeMinutes());

        if (reservationRepository.existsByUtilisateurIdAndStatutAndLimitePresentationAfter(utilisateurId,
                StatutReservation.CONFIRMEE, maintenant)) {
            throw new ReservationException(HttpStatus.CONFLICT, "RESERVATION_EN_COURS",
                    "Vous avez déjà une réservation en cours : annulez-la avant d'en faire une autre.");
        }

        // La place est verrouillée le temps de la vérification : deux conducteurs ne peuvent pas la réserver ensemble.
        Place place = placeRepository.verrouiller(requete.placeId())
                .orElseThrow(() -> new ReservationException(HttpStatus.NOT_FOUND, "PLACE_INCONNUE",
                        "Place introuvable : " + requete.placeId() + "."));
        if (place.getStatut() != StatutPlace.LIBRE) {
            throw new ReservationException(HttpStatus.CONFLICT, "PLACE_INDISPONIBLE",
                    "Cette place n'est plus disponible : choisissez-en une autre.");
        }
        // SCRUM-65 - Une place allouée à un employé sur le créneau (dès maintenant, puisqu'elle est bloquée dès la
        // réservation) n'est pas disponible pour les autres usagers.
        if (allocationRepository.compterChevauchements(place.getId(), maintenant, debut.plusMinutes(duree)) > 0) {
            throw new ReservationException(HttpStatus.CONFLICT, "PLACE_INDISPONIBLE",
                    "Cette place est attribuée au personnel du parking sur ce créneau : choisissez-en une autre.");
        }
        Vehicule vehicule = vehiculeRepository.findByImmatriculation(PaiementService.IMMATRICULATION_TEST)
                .orElseThrow(() -> new ReservationException(HttpStatus.INTERNAL_SERVER_ERROR, "VEHICULE_ABSENT",
                        "Le véhicule de test est absent de la base."));

        // ==================== AJOUT SCRUM-71 ====================
        // Vérification des règles d'accès configurées sur la zone (horaires, type véhicule, liste blanche)
        regleAccesService.verifierAccesZone(place.getZone(), utilisateur, vehicule, debut);
        // ========================================================

        // Le créneau se paie maintenant : si le paiement est refusé, rien n'est réservé.
        if (requete.moyen() == null) {
            throw new ReservationException(HttpStatus.BAD_REQUEST, "PAIEMENT_REQUIS",
                    "Choisissez un moyen de paiement : le créneau se paie à la réservation.");
        }
        BigDecimal montant = PaiementService.calculerMontant(place.getZone().getParking().getTarifHoraire(), duree);
        String referenceTransaction = simulateurPaiement.autoriser(requete.moyen(), requete.numeroCarte(), montant,
                "Park & See · réservation place " + place.getNumero());

        Reservation reservation = new Reservation(nouvelleReference(), place, utilisateur,
                vehicule, debut, debut.plusMinutes(duree), debut.plusMinutes(DELAI_PRESENTATION_MINUTES),
                maintenant.truncatedTo(ChronoUnit.SECONDS));
        reservation.payer(montant, requete.moyen(), referenceTransaction);
        // ReservationRequete.toString() masque le numéro de carte.
        log.info("Réservation payée : {} → {} EUR, référence {}", requete, montant, referenceTransaction);
        reservation = reservationRepository.save(reservation);
        occupationService.changerStatut(place, StatutPlace.RESERVEE, maintenant);

        // SCRUM-23 - Confirmation envoyée au conducteur. Un échec d'envoi ne doit jamais empêcher la réservation.
        try {
            notificationService.envoyerConfirmationReservation(reservation);
        } catch (RuntimeException e) {
            log.warn("Confirmation de la réservation {} non envoyée : {}", reservation.getReference(), e.getMessage());
        }
        return versDto(reservation, maintenant);
    }

    /** Les réservations du conducteur connecté, de la plus récente à la plus ancienne. */
    public List<ReservationDto> lister(Long utilisateurId) {
        LocalDateTime maintenant = LocalDateTime.now();
        return reservationRepository.findByUtilisateurIdOrderByCreeLeDescIdDesc(utilisateurId).stream()
                .map(reservation -> versDto(reservation, maintenant))
                .toList();
    }

    /** Une réservation du conducteur connecté ; 404 si elle n'existe pas ou n'est pas la sienne. */
    public ReservationDto trouver(Long reservationId, Long utilisateurId) {
        return versDto(charger(reservationId, utilisateurId), LocalDateTime.now());
    }

    /**
     * Annulation par le conducteur avant l'expiration : la place redevient libre.
     * 409 si la réservation est déjà annulée, honorée ou expirée.
     */
    @Transactional
    public ReservationDto annuler(Long reservationId, Long utilisateurId) {
        // La place est verrouillée avant de lire la réservation : son statut est celui d'après un éventuel
        // paiement ou une expiration en cours.
        reservationRepository.placeIdDe(reservationId, utilisateurId).ifPresent(placeRepository::verrouiller);
        LocalDateTime maintenant = LocalDateTime.now();
        Reservation reservation = charger(reservationId, utilisateurId);
        if (!reservation.estActive(maintenant)) {
            throw new ReservationException(HttpStatus.CONFLICT, "RESERVATION_CLOTUREE", switch (reservation.statutEffectif(maintenant)) {
                case ANNULEE -> "Cette réservation est déjà annulée.";
                case HONOREE -> "Cette réservation a déjà été utilisée : le stationnement a démarré.";
                default -> "Cette réservation a expiré : elle ne peut plus être annulée.";
            });
        }
        reservation.annuler(maintenant.truncatedTo(ChronoUnit.SECONDS));
        // Remboursement intégral si l'annulation arrive assez tôt ; sinon le montant est conservé.
        if (reservation.getMontantPaye() != null && !maintenant.isAfter(annulationGratuiteJusqua(reservation))) {
            simulateurPaiement.rembourser(reservation.getReferenceTransaction());
            reservation.rembourser(maintenant.truncatedTo(ChronoUnit.SECONDS));
        }
        liberer(reservation.getPlace(), maintenant);
        return versDto(reservation, maintenant);
    }

    /** Heure limite de l'annulation remboursée : {@link #DELAI_ANNULATION_GRATUITE_MINUTES} minutes avant l'arrivée. */
    public static LocalDateTime annulationGratuiteJusqua(Reservation reservation) {
        return reservation.getDebut().minusMinutes(DELAI_ANNULATION_GRATUITE_MINUTES);
    }

    /**
     * Le conducteur signale son arrivée sur sa réservation payée. Vérifie qu'elle est la sienne, en cours, payée, et
     * qu'il n'arrive pas plus de {@link #ARRIVEE_ANTICIPEE_MINUTES} minutes en avance ; la place est verrouillée.
     */
    @Transactional
    public Reservation preparerArrivee(Long reservationId, Long utilisateurId, LocalDateTime maintenant) {
        reservationRepository.placeIdDe(reservationId, utilisateurId).ifPresent(placeRepository::verrouiller);
        Reservation reservation = charger(reservationId, utilisateurId);
        if (!reservation.estActive(maintenant)) {
            throw new ReservationException(HttpStatus.CONFLICT, "RESERVATION_CLOTUREE",
                    "Cette réservation n'est plus en cours : elle a été utilisée, annulée ou a expiré.");
        }
        if (reservation.getMontantPaye() == null) {
            throw new ReservationException(HttpStatus.CONFLICT, "RESERVATION_NON_PAYEE",
                    "Cette réservation n'a pas été payée : payez la place depuis l'écran de paiement.");
        }
        if (maintenant.isBefore(reservation.getDebut().minusMinutes(ARRIVEE_ANTICIPEE_MINUTES))) {
            throw new ReservationException(HttpStatus.CONFLICT, "ARRIVEE_TROP_TOT",
                    "Votre créneau commence à " + reservation.getDebut().toLocalTime() + " : vous pourrez signaler votre "
                            + "arrivée " + ARRIVEE_ANTICIPEE_MINUTES + " minutes avant.");
        }
        return reservation;
    }

    /**
     * US5 - Les réservations confirmées dont la limite de présentation est atteinte à {@code maintenant} (au plus
     * {@code nombreMax}, les plus anciennes d'abord).
     */
    public List<Long> reservationsEchues(LocalDateTime maintenant, int nombreMax) {
        return reservationRepository.echues(StatutReservation.CONFIRMEE, maintenant, PageRequest.of(0, nombreMax));
    }

    /**
     * US5 - Expire une réservation non honorée et libère sa place. Idempotent : sans effet si la réservation n'existe
     * plus, n'est plus confirmée (honorée, annulée ou déjà expirée) ou si sa limite n'est pas atteinte à
     * {@code maintenant}. La place n'est remise à "libre" que si elle est encore "réservée".
     *
     * @return vrai si la réservation vient d'expirer
     */
    @Transactional
    public boolean expirer(Long reservationId, LocalDateTime maintenant) {
        Optional<Long> placeId = reservationRepository.placeIdDe(reservationId);
        if (placeId.isEmpty()) return false;
        placeRepository.verrouiller(placeId.get());
        Reservation reservation = reservationRepository.findById(reservationId).orElse(null);
        if (reservation == null || reservation.getStatut() != StatutReservation.CONFIRMEE || reservation.estActive(maintenant)) {
            return false;
        }
        // L'heure d'expiration est la limite de présentation, quel que soit le moment où passe le traitement.
        reservation.expirer(reservation.getLimitePresentation());
        liberer(reservation.getPlace(), reservation.getLimitePresentation());
        return true;
    }

    /**
     * La réservation en cours du conducteur sur une place réservée, s'il en a une : c'est elle qui l'autorise à payer
     * son stationnement sur cette place (voir PaiementService). Vide pour tout autre conducteur, ou sans compte.
     */
    public Optional<Reservation> reservationActive(Long placeId, Utilisateur utilisateur, LocalDateTime maintenant) {
        if (utilisateur == null) return Optional.empty();
        return reservationRepository.findFirstByPlaceIdAndStatutOrderByIdDesc(placeId, StatutReservation.CONFIRMEE)
                .filter(reservation -> reservation.getUtilisateur().getId().equals(utilisateur.getId()))
                .filter(reservation -> reservation.estActive(maintenant));
    }

    /** Le conducteur s'est présenté : son stationnement a démarré sur la place réservée. */
    @Transactional
    public void honorer(Reservation reservation, Stationnement stationnement, LocalDateTime maintenant) {
        reservation.honorer(stationnement, maintenant.truncatedTo(ChronoUnit.SECONDS));
    }

    /** La place redevient libre, sauf si un autre événement l'a déjà fait changer de statut. */
    private void liberer(Place place, LocalDateTime date) {
        if (place.getStatut() == StatutPlace.RESERVEE) {
            occupationService.changerStatut(place, StatutPlace.LIBRE, date);
        }
    }

    private Reservation charger(Long reservationId, Long utilisateurId) {
        return reservationRepository.findByIdAndUtilisateurId(reservationId, utilisateurId)
                .orElseThrow(() -> new ReservationException(HttpStatus.NOT_FOUND, "RESERVATION_INCONNUE",
                        "Réservation introuvable : " + reservationId + "."));
    }

    /** L'heure d'arrivée : entre maintenant et {@link #AVANCE_MAX_HEURES} heures plus tard. */
    private static LocalDateTime lireDebut(String saisie, LocalDateTime maintenant) {
        if (saisie == null || saisie.isBlank()) {
            throw creneauInvalide("Indiquez l'heure d'arrivée.");
        }
        LocalDateTime debut;
        try {
            debut = LocalDateTime.parse(saisie.trim()).truncatedTo(ChronoUnit.MINUTES);
        } catch (DateTimeParseException e) {
            throw creneauInvalide("L'heure d'arrivée est invalide : le format attendu est AAAA-MM-JJTHH:MM.");
        }
        if (debut.isBefore(maintenant.minusMinutes(TOLERANCE_MINUTES))) {
            throw creneauInvalide("L'heure d'arrivée est déjà passée.");
        }
        if (debut.isAfter(maintenant.plusHours(AVANCE_MAX_HEURES))) {
            throw creneauInvalide("Une place se réserve au plus " + AVANCE_MAX_HEURES + " heures à l'avance.");
        }
        return debut;
    }

    private static int lireDuree(Integer dureeMinutes) {
        if (dureeMinutes == null || dureeMinutes < DUREE_MIN_MINUTES || dureeMinutes > DUREE_MAX_MINUTES) {
            throw creneauInvalide("La durée du créneau va de " + DUREE_MIN_MINUTES + " minutes à "
                    + DUREE_MAX_MINUTES / 60 + " heures.");
        }
        return dureeMinutes;
    }

    private static ReservationException creneauInvalide(String message) {
        return new ReservationException(HttpStatus.BAD_REQUEST, "CRENEAU_INVALIDE", message);
    }

    /** "RES-7F3K9Q2M" : huit caractères sans lettres ni chiffres ambigus (pas de I, O, 0, 1). */
    private String nouvelleReference() {
        String reference;
        do {
            StringBuilder code = new StringBuilder("RES-");
            for (int i = 0; i < 8; i++) {
                code.append(ALPHABET_REFERENCE.charAt(aleatoire.nextInt(ALPHABET_REFERENCE.length())));
            }
            reference = code.toString();
        } while (reservationRepository.existsByReference(reference));
        return reference;
    }

    private static ReservationDto versDto(Reservation reservation, LocalDateTime maintenant) {
        Place place = reservation.getPlace();
        Zone zone = place.getZone();
        Parking parking = zone.getParking();
        long minutes = ChronoUnit.MINUTES.between(reservation.getDebut(), reservation.getFin());
        return new ReservationDto(reservation.getId(), reservation.getReference(),
                reservation.statutEffectif(maintenant), reservation.getDebut(), reservation.getFin(),
                reservation.getLimitePresentation(), reservation.getCreeLe(),
                place.getId(), place.getNumero(), zone.getCode(), zone.getNiveau(),
                parking.getId(), parking.getNom(), parking.getAdresse(), parking.getTarifHoraire(),
                PaiementService.calculerMontant(parking.getTarifHoraire(), (int) minutes),
                reservation.getVehicule().getImmatriculation(),
                reservation.getStationnement() == null ? null : reservation.getStationnement().getId(),
                reservation.getClotureeLe(),
                reservation.getMontantPaye(), annulationGratuiteJusqua(reservation),
                reservation.getMontantRembourse(), reservation.getRembourseLe(),
                reservation.getDebut().minusMinutes(ARRIVEE_ANTICIPEE_MINUTES));
    }
}
