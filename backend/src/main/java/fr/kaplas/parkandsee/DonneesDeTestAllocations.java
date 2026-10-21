package fr.kaplas.parkandsee;

import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.repository.AllocationPlaceRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * SCRUM-26 - Gestionnaire et allocations d'exemple du jeu de données de démo (profil "seed"), pour que l'écran
 * d'allocation ne soit pas vide et que la démonstration puisse commencer par la connexion du gestionnaire.
 *
 * Crée un compte gestionnaire (Nathalie Roux) et un second employé (Karim Benali), puis trois allocations sur le
 * Parking Gare Centrale : une en cours et une à venir, plus une terminée. Les employés sont l'agent de test
 * (Sami Durand) et Karim Benali. Les comptes ont le mot de passe de démonstration des autres comptes de test
 * ({@link DonneesDeTest#MOT_DE_PASSE_DEMO}).
 *
 * Chargé une fois l'application prête, après {@link DonneesDeTest} dont il réutilise l'agent et les places. Séparé de
 * cette classe pour que les jeux de données évoluent sans se gêner, comme {@link DonneesDeTestReservations}.
 */
@Component
@Profile("seed")
public class DonneesDeTestAllocations {

    private static final Logger log = LoggerFactory.getLogger(DonneesDeTestAllocations.class);
    private static final String EMAIL_AGENT = "sami.durand@example.com";
    private static final String EMAIL_GESTIONNAIRE = "nathalie.roux@example.com";
    private static final String EMAIL_SECOND_EMPLOYE = "karim.benali@example.com";
    private static final String PARKING = "Parking Gare Centrale";

    private final AllocationPlaceRepository allocationRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final PlaceRepository placeRepository;
    private final PasswordEncoder passwordEncoder;

    public DonneesDeTestAllocations(AllocationPlaceRepository allocationRepository,
                                    UtilisateurRepository utilisateurRepository, PlaceRepository placeRepository,
                                    PasswordEncoder passwordEncoder) {
        this.allocationRepository = allocationRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.placeRepository = placeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void charger() {
        if (allocationRepository.count() > 0) {
            return;
        }
        Optional<Utilisateur> agent = utilisateurRepository.findByEmailIgnoreCase(EMAIL_AGENT);
        Optional<Place> placeEnCours = place("A19");
        Optional<Place> placeAVenir = place("A07");
        Optional<Place> placeTerminee = place("B04");
        if (agent.isEmpty() || placeEnCours.isEmpty() || placeAVenir.isEmpty() || placeTerminee.isEmpty()) {
            return;
        }
        Utilisateur gestionnaire = compte("Roux", "Nathalie", EMAIL_GESTIONNAIRE, Role.GESTIONNAIRE);
        Utilisateur secondEmploye = compte("Benali", "Karim", EMAIL_SECOND_EMPLOYE, Role.AGENT);
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);

        // En cours : commencée il y a deux jours, pour un mois.
        allocation(placeEnCours.get(), agent.get(), gestionnaire, maintenant.minusDays(2), maintenant.plusDays(28));
        // À venir : dans une semaine, pour un mois.
        allocation(placeAVenir.get(), secondEmploye, gestionnaire, maintenant.plusDays(7), maintenant.plusDays(37));
        // Terminée : un mois, finie il y a deux jours.
        allocation(placeTerminee.get(), agent.get(), gestionnaire, maintenant.minusDays(30), maintenant.minusDays(2));

        log.info("Données de test chargées : {} allocations d'exemple, gestionnaire {}", allocationRepository.count(),
                EMAIL_GESTIONNAIRE);
    }

    private Utilisateur compte(String nom, String prenom, String email, Role role) {
        return utilisateurRepository.findByEmailIgnoreCase(email).orElseGet(() -> utilisateurRepository.save(
                new Utilisateur(nom, prenom, email, passwordEncoder.encode(DonneesDeTest.MOT_DE_PASSE_DEMO), role)));
    }

    /**
     * L'allocation, créée trois jours avant son début (ou hier pour une allocation à venir : sa date de création
     * n'est jamais dans le futur), et dont l'employé a été prévenu.
     */
    private void allocation(Place place, Utilisateur employe, Utilisateur gestionnaire, LocalDateTime debut,
                            LocalDateTime fin) {
        LocalDateTime hier = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).minusDays(1);
        LocalDateTime creeLe = debut.minusDays(3).isBefore(hier) ? debut.minusDays(3) : hier;
        AllocationPlace allocation = new AllocationPlace(place, employe, gestionnaire, debut, fin, creeLe);
        allocation.marquerNotifiee(creeLe);
        allocationRepository.save(allocation);
    }

    private Optional<Place> place(String numero) {
        return placeRepository.findAll().stream()
                .filter(place -> place.getNumero().equals(numero)
                        && place.getZone().getParking().getNom().equals(PARKING))
                .findFirst();
    }
}
