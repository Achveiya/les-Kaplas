package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.StatutAllocation;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.AllocationPlaceRepository;
import fr.kaplas.parkandsee.repository.EmployeRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.web.dto.AllocationDto;
import fr.kaplas.parkandsee.web.dto.AllocationRequete;
import fr.kaplas.parkandsee.web.dto.EmployeDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

/**
 * SCRUM-26 - Allocation des places aux employés du parking (SCRUM-65 : API et notification).
 *
 * Un gestionnaire alloue une place à un employé (un compte agent ou gestionnaire) pour une période. Règles :
 * <ul>
 *   <li>la période commence à {@code debut} et finit à {@code fin} (exclue) ; la fin est après le début et dans le
 *       futur, et la période dure au plus {@link #DUREE_MAX_JOURS} jours ;</li>
 *   <li>une place hors service ne s'alloue pas ;</li>
 *   <li>une place n'a qu'une allocation à la fois : une allocation qui chevauche une allocation non révoquée de la
 *       même place est refusée, mais deux périodes qui se suivent exactement sont acceptées ;</li>
 *   <li>le gestionnaire peut révoquer une allocation à venir ou en cours ; la place peut alors être allouée de
 *       nouveau.</li>
 * </ul>
 *
 * Verrouillage : l'allocation et la révocation verrouillent d'abord la place, comme la réservation (US5) : deux
 * allocations simultanées d'une même place se suivent au lieu de se croiser, et la seconde voit la première.
 *
 * Notification : l'employé est prévenu à l'allocation et à la révocation ({@link NotificationAllocation}). Un échec
 * d'envoi n'empêche jamais l'opération : il est journalisé, et {@code notifieeLe} reste vide.
 *
 * Disponibilité (SCRUM-65) : pendant une allocation en cours, la place n'est pas disponible pour les autres usagers.
 * L'API de disponibilité ne la compte pas parmi les places libres et la présente comme « réservée », et la
 * réservation (US5) comme le paiement (US2) la refusent dès que leur période chevauche l'allocation. Le statut
 * enregistré de la place n'est pas modifié : c'est l'allocation, avec ses dates, qui fait foi.
 */
@Service
@Transactional(readOnly = true)
public class AllocationService {

    private static final Logger log = LoggerFactory.getLogger(AllocationService.class);

    /** Une allocation dure au plus un an (366 jours). */
    public static final int DUREE_MAX_JOURS = 366;
    /** Les comptes à qui une place peut être allouée : tous ceux qui travaillent pour le parking. */
    public static final Set<Role> ROLES_EMPLOYES = Set.of(Role.AGENT, Role.GESTIONNAIRE);

    private final AllocationPlaceRepository allocationRepository;
    private final PlaceRepository placeRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final EmployeRepository employeRepository;
    private final NotificationAllocation notification;

    public AllocationService(AllocationPlaceRepository allocationRepository, PlaceRepository placeRepository,
                             UtilisateurRepository utilisateurRepository, EmployeRepository employeRepository,
                             NotificationAllocation notification) {
        this.allocationRepository = allocationRepository;
        this.placeRepository = placeRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.employeRepository = employeRepository;
        this.notification = notification;
    }

    /**
     * Alloue la place à l'employé pour la période, au nom du gestionnaire connecté, et prévient l'employé.
     * 400 place, employé ou période invalide (ou employé qui n'est pas un compte du parking) ; 404 place ou employé
     * inconnu ; 409 place hors service ou déjà allouée sur tout ou partie de la période.
     */
    @Transactional
    public AllocationDto allouer(AllocationRequete requete, Long gestionnaireId) {
        LocalDateTime maintenant = LocalDateTime.now();
        if (requete.placeId() == null) {
            throw new AllocationException(HttpStatus.BAD_REQUEST, "PLACE_REQUISE", "Indiquez la place à allouer.");
        }
        if (requete.employeId() == null) {
            throw new AllocationException(HttpStatus.BAD_REQUEST, "EMPLOYE_REQUIS", "Indiquez l'employé.");
        }
        LocalDateTime debut = lireDate(requete.debut(), "de début");
        LocalDateTime fin = lireDate(requete.fin(), "de fin");
        verifierPeriode(debut, fin, maintenant);

        Utilisateur gestionnaire = utilisateurRepository.findById(gestionnaireId).orElseThrow();
        Utilisateur employe = utilisateurRepository.findById(requete.employeId())
                .orElseThrow(() -> new AllocationException(HttpStatus.NOT_FOUND, "EMPLOYE_INCONNU",
                        "Employé introuvable : " + requete.employeId() + "."));
        if (!ROLES_EMPLOYES.contains(employe.getRole())) {
            throw new AllocationException(HttpStatus.BAD_REQUEST, "COMPTE_NON_EMPLOYE",
                    "Une place ne peut être allouée qu'à un employé du parking, pas à un compte conducteur.");
        }

        // La place est verrouillée le temps de la vérification : deux allocations ne peuvent pas la prendre ensemble.
        Place place = placeRepository.verrouiller(requete.placeId())
                .orElseThrow(() -> new AllocationException(HttpStatus.NOT_FOUND, "PLACE_INCONNUE",
                        "Place introuvable : " + requete.placeId() + "."));
        if (place.getStatut() == StatutPlace.HORS_SERVICE) {
            throw new AllocationException(HttpStatus.CONFLICT, "PLACE_HORS_SERVICE",
                    "Cette place est hors service : elle ne peut pas être allouée.");
        }
        // SCRUM-65 - Une allocation qui commence dès maintenant ne peut pas prendre une place où un conducteur est garé
        // ou qu'il a réservée : la place doit être libre.
        if (!debut.isAfter(maintenant) && place.getStatut() != StatutPlace.LIBRE) {
            throw new AllocationException(HttpStatus.CONFLICT, "PLACE_OCCUPEE",
                    "Cette place est occupée ou réservée par un conducteur en ce moment : choisissez une autre place, "
                            + "ou une date de début plus tard.");
        }
        if (allocationRepository.compterChevauchements(place.getId(), debut, fin) > 0) {
            throw new AllocationException(HttpStatus.CONFLICT, "PLACE_DEJA_ALLOUEE",
                    "Cette place est déjà allouée sur tout ou partie de cette période.");
        }

        AllocationPlace allocation = allocationRepository.save(new AllocationPlace(place, employe, gestionnaire,
                debut, fin, maintenant.truncatedTo(ChronoUnit.SECONDS)));
        try {
            notification.attribution(allocation);
            allocation.marquerNotifiee(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        } catch (RuntimeException e) {
            log.warn("Notification d'allocation non envoyée (allocation {}) : {}", allocation.getId(), e.getMessage());
        }
        return versDto(allocation, maintenant);
    }

    /** Les allocations, de la plus récente à la plus ancienne ; limitées aux places d'un parking si {@code parkingId}. */
    public List<AllocationDto> lister(Long parkingId) {
        LocalDateTime maintenant = LocalDateTime.now();
        List<AllocationPlace> allocations = parkingId == null
                ? allocationRepository.toutes()
                : allocationRepository.duParking(parkingId);
        return allocations.stream().map(allocation -> versDto(allocation, maintenant)).toList();
    }

    /** Une allocation ; 404 si elle n'existe pas. */
    public AllocationDto trouver(Long allocationId) {
        return versDto(charger(allocationId), LocalDateTime.now());
    }

    /**
     * Révoque une allocation à venir ou en cours et prévient l'employé ; la place peut être allouée de nouveau.
     * 404 si elle n'existe pas ; 409 si elle est déjà révoquée ou terminée.
     */
    @Transactional
    public AllocationDto revoquer(Long allocationId) {
        // La place est verrouillée avant de lire l'allocation : son état est celui d'après une allocation en cours.
        allocationRepository.placeIdDe(allocationId).ifPresent(placeRepository::verrouiller);
        LocalDateTime maintenant = LocalDateTime.now();
        AllocationPlace allocation = charger(allocationId);
        StatutAllocation statut = allocation.statutA(maintenant);
        if (statut == StatutAllocation.REVOQUEE) {
            throw new AllocationException(HttpStatus.CONFLICT, "ALLOCATION_CLOTUREE",
                    "Cette allocation est déjà révoquée.");
        }
        if (statut == StatutAllocation.TERMINEE) {
            throw new AllocationException(HttpStatus.CONFLICT, "ALLOCATION_CLOTUREE",
                    "Cette allocation est terminée : elle ne peut plus être révoquée.");
        }
        allocation.revoquer(maintenant.truncatedTo(ChronoUnit.SECONDS));
        try {
            notification.revocation(allocation);
        } catch (RuntimeException e) {
            log.warn("Notification de révocation non envoyée (allocation {}) : {}", allocation.getId(), e.getMessage());
        }
        return versDto(allocation, maintenant);
    }

    /** Les employés à qui une place peut être allouée, par ordre alphabétique. */
    public List<EmployeDto> employes() {
        return employeRepository.findByRoleInOrderByNomAscPrenomAsc(ROLES_EMPLOYES).stream()
                .map(EmployeDto::depuis)
                .toList();
    }

    private AllocationPlace charger(Long allocationId) {
        return allocationRepository.charger(allocationId)
                .orElseThrow(() -> new AllocationException(HttpStatus.NOT_FOUND, "ALLOCATION_INCONNUE",
                        "Allocation introuvable : " + allocationId + "."));
    }

    /** Une date AAAA-MM-JJTHH:MM, à la minute près. */
    private static LocalDateTime lireDate(String saisie, String libelle) {
        if (saisie == null || saisie.isBlank()) {
            throw periodeInvalide("Indiquez la date " + libelle + " de l'allocation.");
        }
        try {
            return LocalDateTime.parse(saisie.trim()).truncatedTo(ChronoUnit.MINUTES);
        } catch (DateTimeParseException e) {
            throw periodeInvalide("La date " + libelle + " est invalide : le format attendu est AAAA-MM-JJTHH:MM.");
        }
    }

    private static void verifierPeriode(LocalDateTime debut, LocalDateTime fin, LocalDateTime maintenant) {
        if (!fin.isAfter(debut)) {
            throw periodeInvalide("La fin de l'allocation doit être après son début.");
        }
        if (!fin.isAfter(maintenant)) {
            throw periodeInvalide("La fin de l'allocation est déjà passée.");
        }
        if (Duration.between(debut, fin).compareTo(Duration.ofDays(DUREE_MAX_JOURS)) > 0) {
            throw periodeInvalide("Une allocation dure au plus " + DUREE_MAX_JOURS + " jours.");
        }
    }

    private static AllocationException periodeInvalide(String message) {
        return new AllocationException(HttpStatus.BAD_REQUEST, "PERIODE_INVALIDE", message);
    }

    private static AllocationDto versDto(AllocationPlace allocation, LocalDateTime maintenant) {
        Place place = allocation.getPlace();
        Zone zone = place.getZone();
        Parking parking = zone.getParking();
        Utilisateur employe = allocation.getEmploye();
        Utilisateur gestionnaire = allocation.getAttribueePar();
        return new AllocationDto(allocation.getId(), allocation.statutA(maintenant), allocation.getDebut(),
                allocation.getFin(), allocation.getCreeLe(), allocation.getRevoqueeLe(), allocation.getNotifieeLe(),
                place.getId(), place.getNumero(), zone.getCode(), zone.getNiveau(), parking.getId(), parking.getNom(),
                employe.getId(), employe.getPrenom() + " " + employe.getNom(), employe.getEmail(),
                gestionnaire.getPrenom() + " " + gestionnaire.getNom());
    }
}
