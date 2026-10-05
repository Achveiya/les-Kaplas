package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Paiement;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutPaiement;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.PaiementRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.web.dto.PaiementDto;
import fr.kaplas.parkandsee.web.dto.PaiementRequete;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** US2 - Paiement (simulé) du stationnement : le paiement accepté démarre le stationnement de la place. */
@Service
@Transactional(readOnly = true)
public class PaiementService {

    /**
     * Véhicule utilisé tant que la connexion (US16) n'existe pas : celui du conducteur du jeu de données de test.
     * À remplacer par le véhicule du conducteur connecté.
     */
    public static final String IMMATRICULATION_TEST = "AB-123-CD";

    private final PlaceRepository placeRepository;
    private final VehiculeRepository vehiculeRepository;
    private final StationnementRepository stationnementRepository;
    private final PaiementRepository paiementRepository;
    private final SimulateurPaiement simulateurPaiement;

    public PaiementService(PlaceRepository placeRepository, VehiculeRepository vehiculeRepository,
                           StationnementRepository stationnementRepository, PaiementRepository paiementRepository,
                           SimulateurPaiement simulateurPaiement) {
        this.placeRepository = placeRepository;
        this.vehiculeRepository = vehiculeRepository;
        this.stationnementRepository = stationnementRepository;
        this.paiementRepository = paiementRepository;
        this.simulateurPaiement = simulateurPaiement;
    }

    /**
     * Paie le stationnement d'une place libre. Le montant est calculé ici (tarif horaire x durée), jamais reçu
     * du navigateur. Si le paiement est accepté, le stationnement est créé et la place passe à "occupée" ;
     * s'il est refusé ou en erreur, rien n'est enregistré.
     */
    @Transactional
    public PaiementDto payer(PaiementRequete requete) {
        Place place = placeRepository.findById(requete.placeId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Place introuvable : " + requete.placeId()));
        if (place.getStatut() != StatutPlace.LIBRE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette place n'est plus libre.");
        }
        Vehicule vehicule = vehiculeRepository.findByImmatriculation(IMMATRICULATION_TEST)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Le véhicule de test est absent de la base."));

        BigDecimal montant = calculerMontant(place.getZone().getParking().getTarifHoraire(), requete.dureeMinutes());
        String reference = simulateurPaiement.autoriser(requete.moyen(), requete.numeroCarte());

        LocalDateTime maintenant = LocalDateTime.now();
        Stationnement stationnement = stationnementRepository.save(new Stationnement(vehicule, place,
                vehicule.getProprietaire(), maintenant, maintenant.plusMinutes(requete.dureeMinutes())));
        place.setStatut(StatutPlace.OCCUPEE);

        Paiement paiement = new Paiement(stationnement, montant, requete.moyen(), maintenant);
        paiement.setStatut(StatutPaiement.VALIDE);
        paiement.setReferenceTransaction(reference);
        return versDto(paiementRepository.save(paiement));
    }

    /** Un paiement avec son stationnement : le reçu. */
    public PaiementDto trouver(Long paiementId) {
        return versDto(paiementRepository.findById(paiementId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Paiement introuvable : " + paiementId)));
    }

    /** Tarif horaire x durée, arrondi au centime. */
    static BigDecimal calculerMontant(BigDecimal tarifHoraire, int dureeMinutes) {
        return tarifHoraire.multiply(BigDecimal.valueOf(dureeMinutes))
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
    }

    private static PaiementDto versDto(Paiement paiement) {
        Stationnement stationnement = paiement.getStationnement();
        Zone zone = stationnement.getPlace().getZone();
        Parking parking = zone.getParking();
        return new PaiementDto(paiement.getId(), paiement.getStatut(), paiement.getMontant(), paiement.getMoyen(),
                paiement.getDatePaiement().truncatedTo(ChronoUnit.SECONDS), paiement.getReferenceTransaction(),
                stationnement.getId(),
                stationnement.getDebut().truncatedTo(ChronoUnit.SECONDS),
                stationnement.getFinPrevue().truncatedTo(ChronoUnit.SECONDS),
                stationnement.getPlace().getNumero(), zone.getCode(), zone.getNiveau(),
                parking.getId(), parking.getNom(), parking.getAdresse(), parking.getTarifHoraire(),
                stationnement.getVehicule().getImmatriculation());
    }
}
