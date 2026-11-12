package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Paiement;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutPaiement;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.TypePaiement;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.AllocationPlaceRepository;
import fr.kaplas.parkandsee.repository.PaiementRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.web.dto.PaiementDto;
import fr.kaplas.parkandsee.web.dto.PaiementRequete;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * US2 / US17 - Paiement (simulé) du stationnement : le paiement accepté démarre le stationnement de la place,
 * ou prolonge un stationnement en cours.
 */
@Service
@Transactional(readOnly = true)
public class PaiementService {

    /**
     * Véhicule de tous les stationnements tant que les comptes n'ont pas leurs véhicules : celui du jeu de
     * données de test. Il sert aussi au conducteur connecté ; seul le compte est rattaché au paiement.
     */
    public static final String IMMATRICULATION_TEST = "AB-123-CD";

    private static final Logger log = LoggerFactory.getLogger(PaiementService.class);

    private final PlaceRepository placeRepository;
    private final VehiculeRepository vehiculeRepository;
    private final StationnementRepository stationnementRepository;
    private final PaiementRepository paiementRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final SimulateurPaiement simulateurPaiement;
    private final ReservationService reservationService;
    private final AllocationPlaceRepository allocationRepository;
    private final OccupationService occupationService;

    public PaiementService(PlaceRepository placeRepository, VehiculeRepository vehiculeRepository,
                           StationnementRepository stationnementRepository, PaiementRepository paiementRepository,
                           UtilisateurRepository utilisateurRepository, SimulateurPaiement simulateurPaiement,
                           ReservationService reservationService,
                           AllocationPlaceRepository allocationRepository, OccupationService occupationService) {
        this.placeRepository = placeRepository;
        this.vehiculeRepository = vehiculeRepository;
        this.stationnementRepository = stationnementRepository;
        this.paiementRepository = paiementRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.simulateurPaiement = simulateurPaiement;
        this.reservationService = reservationService;
        this.allocationRepository = allocationRepository;
        this.occupationService = occupationService;
    }

    /**
     * Paie soit un nouveau stationnement (requête avec une place), soit la prolongation d'un stationnement
     * en cours (requête avec un stationnement). Le montant est calculé ici (tarif horaire x durée), jamais reçu
     * du navigateur. Si le paiement est refusé ou en erreur, rien n'est enregistré.
     *
     * @param utilisateurId le compte du conducteur connecté, auquel le paiement est rattaché ; null pour un
     *                      paiement sans compte
     */
    @Transactional
    public PaiementDto payer(PaiementRequete requete, Long utilisateurId) {
        if ((requete.placeId() == null) == (requete.stationnementId() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Indiquez soit la place à payer, soit le stationnement à prolonger.");
        }
        Utilisateur payeur = utilisateurId == null ? null : utilisateurRepository.findById(utilisateurId).orElse(null);
        return requete.stationnementId() != null ? payerProlongation(requete, payeur) : payerPlace(requete, payeur);
    }

    /** Paiement accepté : le stationnement est créé (au nom du payeur s'il est connecté) et la place passe à "occupée". */
    private PaiementDto payerPlace(PaiementRequete requete, Utilisateur payeur) {
        // La place est verrouillée jusqu'à la fin du paiement (US5) : deux paiements, ou un paiement et l'expiration
        // de sa réservation, ne peuvent pas la prendre en même temps.
        Place place = placeRepository.verrouiller(requete.placeId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Place introuvable : " + requete.placeId()));
        LocalDateTime maintenant = LocalDateTime.now();
        // US5 - Une place réservée ne se paie que par le conducteur qui l'a réservée, avant la limite de présentation.
        Reservation reservation = place.getStatut() == StatutPlace.RESERVEE
                ? reservationService.reservationActive(place.getId(), payeur, maintenant).orElse(null) : null;
        if (place.getStatut() != StatutPlace.LIBRE && reservation == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette place n'est plus libre.");
        }
        // Réservation déjà payée : le conducteur signale son arrivée, il ne repaie pas.
        if (reservation != null && reservation.getMontantPaye() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Votre réservation est déjà payée : signalez votre arrivée depuis la réservation.");
        }
        // SCRUM-65 - Une place allouée à un employé pendant la durée payée n'est pas disponible pour les usagers.
        if (allocationRepository.compterChevauchements(place.getId(), maintenant,
                maintenant.plusMinutes(requete.dureeMinutes())) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette place est attribuée au personnel du parking.");
        }
        Vehicule vehicule = vehiculeRepository.findByImmatriculation(IMMATRICULATION_TEST)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Le véhicule de test est absent de la base."));

        BigDecimal montant = calculerMontant(place.getZone().getParking().getTarifHoraire(), requete.dureeMinutes());
        String reference = simulateurPaiement.autoriser(requete.moyen(), requete.numeroCarte(), montant,
                "Park & See · stationnement");

        LocalDateTime fin = maintenant.plusMinutes(requete.dureeMinutes());
        Stationnement stationnement = stationnementRepository.save(new Stationnement(vehicule, place,
                payeur, maintenant, fin));
        occupationService.changerStatut(place, StatutPlace.OCCUPEE, maintenant);
        if (reservation != null) {
            // Le conducteur s'est présenté : sa réservation est honorée.
            reservationService.honorer(reservation, stationnement, maintenant);
        }

        return enregistrer(stationnement, payeur, montant, requete, reference, maintenant,
                TypePaiement.INITIAL, maintenant, fin);
    }

    /**
     * Arrivée du conducteur sur sa réservation payée d'avance : le stationnement démarre maintenant et se termine à la
     * fin du créneau réservé, sans nouveau paiement. Le paiement fait à la réservation devient le reçu du
     * stationnement (même montant, même référence).
     */
    @Transactional
    public PaiementDto arriver(Long reservationId, Long utilisateurId) {
        LocalDateTime maintenant = LocalDateTime.now();
        Reservation reservation = reservationService.preparerArrivee(reservationId, utilisateurId, maintenant);
        Place place = reservation.getPlace();
        Utilisateur conducteur = reservation.getUtilisateur();

        Stationnement stationnement = stationnementRepository.save(new Stationnement(reservation.getVehicule(), place,
                conducteur, maintenant, reservation.getFin()));
        occupationService.changerStatut(place, StatutPlace.OCCUPEE, maintenant);
        reservationService.honorer(reservation, stationnement, maintenant);

        Paiement paiement = new Paiement(stationnement, reservation.getMontantPaye(), reservation.getMoyenPaiement(),
                reservation.getCreeLe());
        paiement.setStatut(StatutPaiement.VALIDE);
        paiement.setReferenceTransaction(reservation.getReferenceTransaction());
        paiement.setPeriode(TypePaiement.INITIAL, reservation.getDebut(), reservation.getFin());
        paiement.setUtilisateur(conducteur);
        return versDto(paiementRepository.save(paiement));
    }

    /** Paiement accepté : la fin prévue du stationnement est repoussée de la durée payée. */
    private PaiementDto payerProlongation(PaiementRequete requete, Utilisateur payeur) {
        Stationnement stationnement = stationnementRepository.findById(requete.stationnementId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Stationnement introuvable : " + requete.stationnementId()));
        LocalDateTime maintenant = LocalDateTime.now();
        if (StationnementService.statutEffectif(stationnement, maintenant) != StatutStationnement.EN_COURS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ce stationnement est terminé : il ne peut plus être prolongé.");
        }

        Parking parking = stationnement.getPlace().getZone().getParking();
        BigDecimal montant = calculerMontant(parking.getTarifHoraire(), requete.dureeMinutes());
        String reference = simulateurPaiement.autoriser(requete.moyen(), requete.numeroCarte(), montant,
                "Park & See · stationnement");

        LocalDateTime ancienneFin = stationnement.getFinPrevue();
        LocalDateTime nouvelleFin = ancienneFin.plusMinutes(requete.dureeMinutes());
        stationnement.setFinPrevue(nouvelleFin);

        return enregistrer(stationnement, payeur, montant, requete, reference, maintenant,
                TypePaiement.PROLONGATION, ancienneFin, nouvelleFin);
    }

    private PaiementDto enregistrer(Stationnement stationnement, Utilisateur payeur, BigDecimal montant,
                                    PaiementRequete requete,
                                    String reference, LocalDateTime date, TypePaiement type,
                                    LocalDateTime periodeDebut, LocalDateTime periodeFin) {
        Paiement paiement = new Paiement(stationnement, montant, requete.moyen(), date);
        paiement.setStatut(StatutPaiement.VALIDE);
        paiement.setReferenceTransaction(reference);
        // Trace du paiement : PaiementRequete.toString() masque le numéro de carte, qui n'est jamais écrit dans un log.
        log.info("Paiement accepté : {} → {} EUR, référence {}", requete, montant, reference);
        paiement.setPeriode(type, periodeDebut, periodeFin);
        paiement.setUtilisateur(payeur);
        return versDto(paiementRepository.save(paiement));
    }

    /** Un paiement avec son stationnement : le reçu. */
    public PaiementDto trouver(Long paiementId) {
        return versDto(paiementRepository.findById(paiementId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Paiement introuvable : " + paiementId)));
    }

    /** US16 - Les paiements rattachés à un compte, du plus récent au plus ancien. */
    public List<PaiementDto> paiementsDe(Long utilisateurId) {
        return paiementRepository.findByUtilisateurIdOrderByDatePaiementDescIdDesc(utilisateurId).stream()
                .map(PaiementService::versDto)
                .toList();
    }

    /** Tarif horaire x durée, arrondi au centime. */
    public static BigDecimal calculerMontant(BigDecimal tarifHoraire, int dureeMinutes) {
        return tarifHoraire.multiply(BigDecimal.valueOf(dureeMinutes))
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
    }

    private static PaiementDto versDto(Paiement paiement) {
        Stationnement stationnement = paiement.getStationnement();
        Zone zone = stationnement.getPlace().getZone();
        Parking parking = zone.getParking();
        // Paiements enregistrés avant l'ajout du type et de la période : un paiement initial sur tout le stationnement.
        TypePaiement type = paiement.getType() != null ? paiement.getType() : TypePaiement.INITIAL;
        LocalDateTime periodeDebut = paiement.getPeriodeDebut() != null ? paiement.getPeriodeDebut() : stationnement.getDebut();
        LocalDateTime periodeFin = paiement.getPeriodeFin() != null ? paiement.getPeriodeFin() : stationnement.getFinPrevue();
        return new PaiementDto(paiement.getId(), type, paiement.getStatut(), paiement.getMontant(), paiement.getMoyen(),
                paiement.getDatePaiement().truncatedTo(ChronoUnit.SECONDS), paiement.getReferenceTransaction(),
                stationnement.getId(),
                periodeDebut.truncatedTo(ChronoUnit.SECONDS), periodeFin.truncatedTo(ChronoUnit.SECONDS),
                stationnement.getFinPrevue().truncatedTo(ChronoUnit.SECONDS),
                stationnement.getPlace().getNumero(), zone.getCode(), zone.getNiveau(),
                parking.getId(), parking.getNom(), parking.getAdresse(), parking.getTarifHoraire(),
                stationnement.getVehicule().getImmatriculation(), nomPayeur(paiement.getUtilisateur()));
    }

    /** "Camille M." : le reçu se consulte par son adresse, le nom complet et l'e-mail n'y figurent pas. */
    private static String nomPayeur(Utilisateur payeur) {
        if (payeur == null) return null;
        String nom = payeur.getNom();
        return nom == null || nom.isBlank() ? payeur.getPrenom() : payeur.getPrenom() + " " + nom.charAt(0) + ".";
    }
}
