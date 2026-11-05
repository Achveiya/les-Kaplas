package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.ConnexionCalendrier;
import fr.kaplas.parkandsee.domain.FournisseurCalendrier;
import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.repository.AllocationPlaceRepository;
import fr.kaplas.parkandsee.repository.ConnexionCalendrierRepository;
import fr.kaplas.parkandsee.repository.ReservationRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.web.dto.CalendrierDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * SCRUM-34 - Synchronisation des réservations avec le calendrier professionnel.
 *
 * SCRUM-77 (connexion) : l'utilisateur connecte son calendrier ; il reçoit une adresse d'abonnement secrète
 * (iCalendar), qu'il ajoute une fois dans Google Agenda, Outlook ou Apple Calendrier. Le jeton de cette adresse est
 * aléatoire (256 bits) et seul son hachage SHA-256 est stocké.
 *
 * SCRUM-78 (événements) : à chaque lecture de l'adresse, le flux est recalculé à partir des réservations et des
 * allocations du compte. Une réservation faite dans l'application apparaît donc dans le calendrier sans rien
 * ressaisir, et une annulation ou une expiration y met l'événement à jour.
 */
@Service
public class CalendrierService {

    /** Les réservations et allocations terminées depuis plus longtemps ne sont plus envoyées au calendrier. */
    static final int HISTORIQUE_JOURS = 30;
    /** Préfixe de l'adresse d'abonnement ; le frontend y ajoute l'origine du site. */
    public static final String CHEMIN_FLUX = "/api/calendrier/flux/";

    private final ConnexionCalendrierRepository connexionRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final ReservationRepository reservationRepository;
    private final AllocationPlaceRepository allocationRepository;
    private final GenerateurIcs generateurIcs;
    private final SecureRandom aleatoire = new SecureRandom();

    public CalendrierService(ConnexionCalendrierRepository connexionRepository,
                             UtilisateurRepository utilisateurRepository,
                             ReservationRepository reservationRepository,
                             AllocationPlaceRepository allocationRepository, GenerateurIcs generateurIcs) {
        this.connexionRepository = connexionRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.reservationRepository = reservationRepository;
        this.allocationRepository = allocationRepository;
        this.generateurIcs = generateurIcs;
    }

    /** L'état de la connexion du compte, sans l'adresse (le jeton n'est pas conservé). */
    @Transactional(readOnly = true)
    public CalendrierDto etat(Long utilisateurId) {
        return connexionRepository.findByUtilisateurId(utilisateurId)
                .map(connexion -> versDto(connexion, null))
                .orElse(CalendrierDto.deconnecte());
    }

    /**
     * Connecte (ou reconnecte) le calendrier du compte et renvoie l'adresse d'abonnement, une seule fois. Une
     * reconnexion remplace le jeton : l'ancienne adresse cesse aussitôt de fonctionner.
     */
    @Transactional
    public CalendrierDto connecter(Long utilisateurId, FournisseurCalendrier fournisseur) {
        if (fournisseur == null) {
            throw new CalendrierException(HttpStatus.BAD_REQUEST, "FOURNISSEUR_REQUIS",
                    "Choisissez votre calendrier : Google, Outlook, Apple ou autre.");
        }
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String jeton = nouveauJeton();
        Utilisateur utilisateur = utilisateurRepository.findById(utilisateurId).orElseThrow();
        ConnexionCalendrier connexion = connexionRepository.findByUtilisateurId(utilisateurId)
                .map(existante -> {
                    existante.renouveler(fournisseur, empreinte(jeton), maintenant);
                    return existante;
                })
                .orElseGet(() -> new ConnexionCalendrier(utilisateur, fournisseur, empreinte(jeton), maintenant));
        connexionRepository.save(connexion);
        return versDto(connexion, CHEMIN_FLUX + jeton + ".ics");
    }

    /** Déconnecte le calendrier : l'adresse ne renvoie plus rien. Sans effet s'il n'était pas connecté. */
    @Transactional
    public void deconnecter(Long utilisateurId) {
        connexionRepository.findByUtilisateurId(utilisateurId).ifPresent(connexionRepository::delete);
    }

    /** Le flux iCalendar d'une adresse d'abonnement ; 404 si le jeton est inconnu ou a été remplacé. */
    @Transactional
    public String flux(String jeton) {
        ConnexionCalendrier connexion = connexionRepository.findByJetonHash(empreinte(jeton))
                .orElseThrow(() -> new CalendrierException(HttpStatus.NOT_FOUND, "CALENDRIER_INCONNU",
                        "Cette adresse de calendrier n'existe pas ou a été remplacée."));
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        connexion.synchronise(maintenant);

        Long utilisateurId = connexion.getUtilisateur().getId();
        LocalDateTime depuis = maintenant.minusDays(HISTORIQUE_JOURS);
        List<Reservation> reservations = reservationRepository.findByUtilisateurIdOrderByCreeLeDescIdDesc(utilisateurId)
                .stream().filter(reservation -> reservation.getFin().isAfter(depuis)).toList();
        List<AllocationPlace> allocations = allocationRepository.deLEmployeDepuis(utilisateurId, depuis);
        return generateurIcs.calendrier("Park & See · mes places", reservations, allocations, maintenant);
    }

    /** Une réservation du compte en fichier .ics, à ouvrir dans n'importe quel calendrier ; 404 sinon. */
    @Transactional(readOnly = true)
    public String fichierReservation(Long utilisateurId, Long reservationId) {
        Reservation reservation = reservationRepository.findByIdAndUtilisateurId(reservationId, utilisateurId)
                .orElseThrow(() -> new CalendrierException(HttpStatus.NOT_FOUND, "RESERVATION_INCONNUE",
                        "Réservation introuvable."));
        return generateurIcs.calendrier("Park & See", List.of(reservation), List.of(),
                LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
    }

    private static CalendrierDto versDto(ConnexionCalendrier connexion, String adresseFlux) {
        return new CalendrierDto(true, connexion.getFournisseur(), connexion.getConnecteLe(),
                connexion.getDerniereSynchroLe(), adresseFlux);
    }

    private String nouveauJeton() {
        byte[] octets = new byte[32];
        aleatoire.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    private static String empreinte(String jeton) {
        try {
            byte[] hachage = MessageDigest.getInstance("SHA-256").digest(jeton.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hachage);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
