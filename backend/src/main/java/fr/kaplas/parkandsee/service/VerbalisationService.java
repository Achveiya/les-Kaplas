package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.BaremeAmendes;
import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.web.dto.BaremeDto;
import fr.kaplas.parkandsee.web.dto.VerbalisationRequete;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * US13 - Verbalisation d'un véhicule par un agent : contrôle des règles métier puis enregistrement local de
 * l'infraction. L'envoi à l'API de verbalisation à distance est fait ensuite, dans une autre transaction, par
 * {@link TransmissionService} : une API lente ou en panne ne bloque ni ne fait perdre l'enregistrement local.
 */
@Service
public class VerbalisationService {

    /** Délai pendant lequel la même plaque ne peut pas être verbalisée deux fois pour le même motif. */
    static final int DELAI_DOUBLON_MINUTES = 30;
    static final int COMMENTAIRE_MAX = 500;

    private final InfractionRepository infractionRepository;
    private final VehiculeRepository vehiculeRepository;
    private final StationnementRepository stationnementRepository;
    private final PlaceRepository placeRepository;
    private final ZoneRepository zoneRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final NotificationService notificationService;

    public VerbalisationService(InfractionRepository infractionRepository, VehiculeRepository vehiculeRepository,
                                StationnementRepository stationnementRepository, PlaceRepository placeRepository,
                                ZoneRepository zoneRepository, UtilisateurRepository utilisateurRepository,
                                NotificationService notificationService) {
        this.notificationService = notificationService;
        this.infractionRepository = infractionRepository;
        this.vehiculeRepository = vehiculeRepository;
        this.stationnementRepository = stationnementRepository;
        this.placeRepository = placeRepository;
        this.zoneRepository = zoneRepository;
        this.utilisateurRepository = utilisateurRepository;
    }

    /**
     * Vérifie la verbalisation et enregistre l'infraction (transmission EN_ATTENTE). Renvoie son identifiant.
     *
     * <ul>
     *   <li>STATIONNEMENT_EXPIRE : le véhicule doit avoir un stationnement expiré et aucun stationnement valide.</li>
     *   <li>AUCUN_STATIONNEMENT : le véhicule ne doit avoir aucun stationnement, ni valide ni expiré.</li>
     *   <li>STATIONNEMENT_GENANT, PLACE_NON_AUTORISEE, AUTRE : possibles même pour un véhicule qui a payé.</li>
     * </ul>
     */
    @Transactional
    public Long enregistrer(VerbalisationRequete requete, Long agentId) {
        String plaque = ControleService.normaliser(requete.plaque());
        MotifInfraction motif = InfractionService.motif(requete.motif());
        if (motif == null) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "MOTIF_REQUIS", "Choisissez le motif de l'infraction.");
        }
        String commentaire = requete.commentaire() == null || requete.commentaire().isBlank()
                ? null : requete.commentaire().trim();
        if (commentaire != null && commentaire.length() > COMMENTAIRE_MAX) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "COMMENTAIRE_TROP_LONG",
                    "Le commentaire contient " + COMMENTAIRE_MAX + " caractères au plus.");
        }
        if (motif == MotifInfraction.AUTRE && commentaire == null) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "COMMENTAIRE_REQUIS",
                    "Précisez le motif de l'infraction dans le commentaire.");
        }

        LocalDateTime maintenant = LocalDateTime.now();
        Vehicule vehicule = vehiculeRepository.findByImmatriculation(plaque).orElse(null);
        List<Stationnement> stationnements = vehicule == null ? List.of()
                : stationnementRepository.findByVehiculeId(vehicule.getId());
        Optional<Stationnement> valide = plusRecent(stationnements, StatutStationnement.EN_COURS, maintenant);
        Optional<Stationnement> expire = plusRecent(stationnements, StatutStationnement.EXPIRE, maintenant);

        Stationnement stationnement = verifierMotif(motif, valide, expire);
        Place place = lirePlace(requete.placeId());
        Zone zone = lireZone(requete.zoneId());
        if (place != null && zone != null && !place.getZone().getId().equals(zone.getId())) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "LIEU_INCOHERENT",
                    "La place " + place.getNumero() + " n'est pas dans la zone indiquée.");
        }
        // Lieu par défaut : celui du stationnement du véhicule (l'expiré pour un dépassement, sinon le valide, sinon
        // le dernier expiré).
        Stationnement stationnementDuLieu = stationnement != null ? stationnement : valide.or(() -> expire).orElse(null);
        if (place == null && zone == null && stationnementDuLieu != null) {
            place = stationnementDuLieu.getPlace();
            stationnement = stationnementDuLieu;
        }
        if (place != null) zone = place.getZone();
        if (zone == null) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "LIEU_REQUIS",
                    "Ce véhicule n'a pas de stationnement : indiquez la zone ou la place où il est garé.");
        }

        verifierDoublon(plaque, motif, stationnement, maintenant);

        Utilisateur agent = utilisateurRepository.findById(agentId).orElseThrow();
        Infraction infraction = new Infraction(plaque, vehicule, zone, place, stationnement, agent, motif,
                maintenant.truncatedTo(ChronoUnit.SECONDS));
        infraction.setMontant(BaremeAmendes.montant(motif));
        infraction.setCommentaire(commentaire);
        Infraction enregistree = infractionRepository.save(infraction);
        prevenirConducteur(enregistree);
        return enregistree.getId();
    }

    /** Le montant de l'amende de chaque motif. */
    public List<BaremeDto> bareme() {
        return Arrays.stream(MotifInfraction.values())
                .map(motif -> new BaremeDto(motif, BaremeAmendes.montant(motif)))
                .toList();
    }

    /** Vérifie que le motif correspond à la situation du véhicule ; renvoie le stationnement verbalisé, s'il y en a un. */
    private static Stationnement verifierMotif(MotifInfraction motif, Optional<Stationnement> valide,
                                               Optional<Stationnement> expire) {
        boolean motifDePaiement = motif == MotifInfraction.STATIONNEMENT_EXPIRE
                || motif == MotifInfraction.AUCUN_STATIONNEMENT;
        if (motifDePaiement && valide.isPresent()) {
            throw new ControleException(HttpStatus.CONFLICT, "VEHICULE_EN_REGLE",
                    "Ce véhicule a un stationnement payé en cours : il ne peut pas être verbalisé pour ce motif.");
        }
        if (motif == MotifInfraction.STATIONNEMENT_EXPIRE) {
            return expire.orElseThrow(() -> new ControleException(HttpStatus.CONFLICT, "MOTIF_INCOHERENT",
                    "Ce véhicule n'a pas de stationnement expiré : choisissez « Absence de paiement ou de réservation »."));
        }
        if (motif == MotifInfraction.AUCUN_STATIONNEMENT && expire.isPresent()) {
            throw new ControleException(HttpStatus.CONFLICT, "MOTIF_INCOHERENT",
                    "Le stationnement de ce véhicule a expiré : choisissez « Dépassement de temps ».");
        }
        return null;
    }

    private void verifierDoublon(String plaque, MotifInfraction motif, Stationnement stationnement,
                                 LocalDateTime maintenant) {
        boolean dejaVerbalise = stationnement != null && motif == MotifInfraction.STATIONNEMENT_EXPIRE
                ? infractionRepository.existsByStationnementIdAndMotifAndStatutNot(stationnement.getId(), motif,
                        StatutInfraction.ANNULEE)
                : infractionRepository.existsByImmatriculationAndMotifAndDateInfractionAfterAndStatutNot(plaque, motif,
                        maintenant.minusMinutes(DELAI_DOUBLON_MINUTES), StatutInfraction.ANNULEE);
        if (dejaVerbalise) {
            throw new ControleException(HttpStatus.CONFLICT, "DEJA_VERBALISE",
                    "Ce véhicule a déjà été verbalisé pour ce motif. Consultez l'historique des infractions.");
        }
    }

    private Place lirePlace(Long placeId) {
        if (placeId == null) return null;
        return placeRepository.findById(placeId).orElseThrow(() -> new ControleException(HttpStatus.NOT_FOUND,
                "PLACE_INCONNUE", "Place introuvable : " + placeId + "."));
    }

    private Zone lireZone(Long zoneId) {
        if (zoneId == null) return null;
        return zoneRepository.findById(zoneId).orElseThrow(() -> new ControleException(HttpStatus.NOT_FOUND,
                "ZONE_INCONNUE", "Zone introuvable : " + zoneId + "."));
    }

    private static Optional<Stationnement> plusRecent(List<Stationnement> stationnements, StatutStationnement statut,
                                                      LocalDateTime maintenant) {
        return stationnements.stream()
                .filter(s -> StationnementService.statutEffectif(s, maintenant) == statut)
                .max(Comparator.comparing(Stationnement::getFinPrevue));
    }

    /** Avis d'amende au conducteur connu (propriétaire du véhicule, sinon payeur du stationnement). */
    private void prevenirConducteur(Infraction infraction) {
        Utilisateur conducteur = infraction.getVehicule() != null ? infraction.getVehicule().getProprietaire() : null;
        if (conducteur == null && infraction.getStationnement() != null) conducteur = infraction.getStationnement().getUtilisateur();
        if (conducteur == null) return;
        notificationService.envoyerAvisAmende(conducteur.getEmail(), conducteur.getPrenom(),
                "PS-" + String.format("%06d", infraction.getId()), infraction.getImmatriculation(),
                infraction.getMotif().name(), infraction.getMontant().toPlainString(),
                infraction.getZone().getParking().getNom() + " · zone " + infraction.getZone().getCode(),
                infraction.getDateInfraction().toString().replace('T', ' '));
    }
}
