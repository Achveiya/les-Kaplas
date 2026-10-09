package fr.kaplas.parkandsee;

import fr.kaplas.parkandsee.domain.MoyenPaiement;
import fr.kaplas.parkandsee.domain.Paiement;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutPaiement;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePaiement;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.PaiementRepository;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Jeu de données de démo, chargé avec le profil "seed" (inclus dans "local") si la base est vide.
 * Utilisable aussi sur PostgreSQL : --spring.profiles.active=seed
 */
@Component
@Profile("seed")
public class DonneesDeTest implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DonneesDeTest.class);

    private final ParkingRepository parkingRepository;
    private final ZoneRepository zoneRepository;
    private final PlaceRepository placeRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final VehiculeRepository vehiculeRepository;
    private final StationnementRepository stationnementRepository;
    private final PaiementRepository paiementRepository;
    private final PasswordEncoder passwordEncoder;

    /** Mot de passe des comptes de démonstration (Camille Martin, Sami Durand). */
    public static final String MOT_DE_PASSE_DEMO = "demo-kaplas";

    public DonneesDeTest(ParkingRepository parkingRepository, ZoneRepository zoneRepository,
                         PlaceRepository placeRepository, UtilisateurRepository utilisateurRepository,
                         VehiculeRepository vehiculeRepository, StationnementRepository stationnementRepository,
                         PaiementRepository paiementRepository, PasswordEncoder passwordEncoder) {
        this.parkingRepository = parkingRepository;
        this.zoneRepository = zoneRepository;
        this.placeRepository = placeRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.vehiculeRepository = vehiculeRepository;
        this.stationnementRepository = stationnementRepository;
        this.paiementRepository = paiementRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (parkingRepository.count() > 0) {
            return;
        }

        Parking gare = parkingRepository.save(new Parking("Parking Gare Centrale",
                "1 place de la Gare, Noisy-le-Grand", 48.8407, 2.5528, new BigDecimal("2.40")));
        Parking mairie = parkingRepository.save(new Parking("Parking Hôtel de Ville",
                "12 rue de la Mairie, Noisy-le-Grand", 48.8487, 2.5523, new BigDecimal("1.80")));
        Parking descartes = parkingRepository.save(new Parking("Parking Cité Descartes",
                "2 boulevard Blaise Pascal, Noisy-le-Grand", 48.8393, 2.5837, new BigDecimal("2.00")));

        Zone gareA = zoneRepository.save(new Zone(gare, "A", "Niveau 0 - Zone A", 0));
        Zone gareB = zoneRepository.save(new Zone(gare, "B", "Niveau -1 - Zone B", -1));
        Zone mairieA = zoneRepository.save(new Zone(mairie, "A", "Niveau 0 - Zone A", 0));
        Zone descartesA = zoneRepository.save(new Zone(descartes, "A", "Niveau 0 - Zone A", 0));
        Zone descartesB = zoneRepository.save(new Zone(descartes, "B", "Niveau -1 - Zone B", -1));

        creerPlaces(gareA, 20, 2.10);
        creerPlaces(gareB, 15, 1.90);
        Place occupee = creerPlaces(mairieA, 16, null);
        Place occupeeDescartesA = creerPlaces(descartesA, 15, null);
        Place occupeeDescartesB = creerPlaces(descartesB, 10, 2.00);

        Utilisateur conducteur = new Utilisateur("Martin", "Camille", "camille.martin@example.com",
                passwordEncoder.encode(MOT_DE_PASSE_DEMO), Role.CONDUCTEUR);
        utilisateurRepository.save(conducteur);
        Utilisateur agent = new Utilisateur("Durand", "Sami", "sami.durand@example.com",
                passwordEncoder.encode(MOT_DE_PASSE_DEMO), Role.AGENT);
        agent.setNumeroBadge("BADGE-0001");
        utilisateurRepository.save(agent);

        Vehicule vehicule = new Vehicule("AB-123-CD", TypeVehicule.VOITURE, conducteur);
        vehicule.setLongueur(4.20);
        vehicule.setLargeur(1.80);
        vehicule.setHauteur(1.50);
        vehiculeRepository.save(vehicule);

        LocalDateTime maintenant = LocalDateTime.now();
        Stationnement stationnement = stationnementRepository.save(new Stationnement(vehicule, occupee, conducteur,
                maintenant.minusMinutes(50), maintenant.plusMinutes(10)));
        Paiement paiement = new Paiement(stationnement, new BigDecimal("1.80"), MoyenPaiement.CB,
                maintenant.minusMinutes(50));
        paiement.setStatut(StatutPaiement.VALIDE);
        paiement.setPeriode(TypePaiement.INITIAL, stationnement.getDebut(), stationnement.getFinPrevue());
        paiement.setReferenceTransaction("SIMU-DEMO0001");
        paiement.setUtilisateur(conducteur);
        paiementRepository.save(paiement);

        // US10 - Véhicules à contrôler : un en règle, un dont le stationnement a expiré, un sans stationnement.
        Vehicule enRegle = vehiculeRepository.save(new Vehicule("GH-789-JK", TypeVehicule.VOITURE, null));
        stationnementRepository.save(new Stationnement(enRegle, occupeeDescartesB, null,
                maintenant.minusMinutes(30), maintenant.plusHours(4)));
        Vehicule expire = vehiculeRepository.save(new Vehicule("EF-456-GH", TypeVehicule.UTILITAIRE, null));
        stationnementRepository.save(new Stationnement(expire, occupeeDescartesA, null,
                maintenant.minusMinutes(85), maintenant.minusMinutes(25)));
        vehiculeRepository.save(new Vehicule("JK-012-LM", TypeVehicule.MOTO, null));

        log.info("Données de test chargées : {} parkings, {} places", parkingRepository.count(), placeRepository.count());
    }

    /**
     * Crée des places numérotées (la première PMR, la deuxième électrique, la cinquième pour les motos,
     * les autres standard) dont une sur trois est occupée ; renvoie la dernière place occupée.
     * La place moto est trop petite pour la voiture de test : elle montre une place "non adaptée" (US3).
     */
    private Place creerPlaces(Zone zone, int nombre, Double hauteurMax) {
        Place derniereOccupee = null;
        for (int i = 1; i <= nombre; i++) {
            TypePlace type = i == 1 ? TypePlace.PMR : i == 2 ? TypePlace.ELECTRIQUE
                    : i == 5 ? TypePlace.MOTO : TypePlace.STANDARD;
            double longueur = type == TypePlace.MOTO ? 2.20 : 5.00;
            double largeur = type == TypePlace.PMR ? 3.30 : type == TypePlace.MOTO ? 1.20 : 2.50;
            Place place = new Place(zone, zone.getCode() + String.format("%02d", i), type, longueur, largeur, hauteurMax);
            place.setPosition((i - 1) % 5 * 30, (i - 1) / 5 * 60);
            if (i % 3 == 0) {
                place.setStatut(StatutPlace.OCCUPEE);
                derniereOccupee = place;
            }
            placeRepository.save(place);
        }
        return derniereOccupee;
    }
}
