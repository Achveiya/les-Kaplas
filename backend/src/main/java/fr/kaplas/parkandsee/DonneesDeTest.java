package fr.kaplas.parkandsee;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.MoyenPaiement;
import fr.kaplas.parkandsee.domain.Paiement;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutPaiement;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePaiement;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.InfractionRepository;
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
    private final InfractionRepository infractionRepository;
    private final PasswordEncoder passwordEncoder;

    /** Mot de passe des comptes de démonstration (Camille Martin, Sami Durand, Nathalie Roux). */
    public static final String MOT_DE_PASSE_DEMO = "demo-kaplas";

    public DonneesDeTest(ParkingRepository parkingRepository, ZoneRepository zoneRepository,
                         PlaceRepository placeRepository, UtilisateurRepository utilisateurRepository,
                         VehiculeRepository vehiculeRepository, StationnementRepository stationnementRepository,
                         PaiementRepository paiementRepository, InfractionRepository infractionRepository,
                         PasswordEncoder passwordEncoder) {
        this.parkingRepository = parkingRepository;
        this.zoneRepository = zoneRepository;
        this.placeRepository = placeRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.vehiculeRepository = vehiculeRepository;
        this.stationnementRepository = stationnementRepository;
        this.paiementRepository = paiementRepository;
        this.infractionRepository = infractionRepository;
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
        // US12 - Gestionnaire : suit l'occupation des parkings dans le temps. DonneesDeTestAllocations (SCRUM-26)
        // reprend ce compte pour ses allocations d'exemple.
        utilisateurRepository.save(new Utilisateur("Roux", "Nathalie", "nathalie.roux@example.com",
                passwordEncoder.encode(MOT_DE_PASSE_DEMO), Role.GESTIONNAIRE));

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
        Vehicule expire = vehiculeRepository.save(new Vehicule("EF-456-GH", TypeVehicule.UTILITAIRE, conducteur));
        stationnementRepository.save(new Stationnement(expire, occupeeDescartesA, null,
                maintenant.minusMinutes(85), maintenant.minusMinutes(25)));
        Vehicule sansStationnement = vehiculeRepository.save(new Vehicule("JK-012-LM", TypeVehicule.MOTO, null));
        // Dépassement léger (6 min, sous la tolérance de 10 min affichée à l'agent) : étiquette orange à la démo.
        Vehicule leger = vehiculeRepository.save(new Vehicule("GH-221-KL", TypeVehicule.VOITURE, null));
        stationnementRepository.save(new Stationnement(leger, place(gareB, "B03"), null,
                maintenant.minusMinutes(66), maintenant.minusMinutes(6)));

        // US14 - Historique des infractions relevées par l'agent : toutes les zones, tous les motifs et statuts,
        // sur les 40 derniers jours. Les plaques absentes de la table vehicule n'ont pas de véhicule rattaché.
        // EF-456-GH (stationnement expiré) n'est pas encore verbalisé : c'est le véhicule de la démo de l'US13.
        // Amende à payer pour Camille (son véhicule AB-123-CD) : elle la voit et la paie dans « Mon compte ».
        infraction("AB-123-CD", vehicule, mairieA, place(mairieA, "A12"), null, agent,
                MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusDays(2), "35.00", StatutInfraction.EMISE,
                "Ticket expiré depuis 25 min.");
        infraction("PQ-234-RS", null, descartesA, place(descartesA, "A12"), null, agent,
                MotifInfraction.STATIONNEMENT_GENANT, maintenant.minusMinutes(40), "35.00", StatutInfraction.EMISE,
                "Véhicule garé dans l'allée de circulation.");
        infraction("JK-012-LM", sansStationnement, gareA, place(gareA, "A04"), null, agent,
                MotifInfraction.AUCUN_STATIONNEMENT, maintenant.minusHours(2), "35.00", StatutInfraction.EMISE, null);
        infraction("LM-345-NP", null, gareA, place(gareA, "A07"), null, agent,
                MotifInfraction.AUCUN_STATIONNEMENT, maintenant.minusDays(1), "35.00", StatutInfraction.PAYEE, null);
        infraction("QR-678-ST", null, gareA, place(gareA, "A01"), null, agent,
                MotifInfraction.PLACE_NON_AUTORISEE, maintenant.minusDays(1).minusHours(3), "135.00",
                StatutInfraction.EMISE, "Place PMR occupée sans carte de stationnement.");
        infraction("UV-901-WX", null, gareB, place(gareB, "B03"), null, agent,
                MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusDays(2), "35.00", StatutInfraction.CONTESTEE,
                "Le conducteur indique un horodateur en panne.");
        infraction("CD-234-EF", null, mairieA, place(mairieA, "A06"), null, agent,
                MotifInfraction.AUCUN_STATIONNEMENT, maintenant.minusDays(3), "35.00", StatutInfraction.EMISE, null);
        infraction("AB-123-CD", vehicule, mairieA, occupee, null, agent,
                MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusDays(5), "35.00", StatutInfraction.PAYEE, null);
        infraction("GH-567-IJ", null, descartesB, place(descartesB, "B02"), null, agent,
                MotifInfraction.PLACE_NON_AUTORISEE, maintenant.minusDays(6), "135.00", StatutInfraction.ANNULEE,
                "Véhicule électrique en charge : verbalisation annulée.");
        infraction("KL-890-MN", null, gareA, place(gareA, "A10"), null, agent,
                MotifInfraction.STATIONNEMENT_EXPIRE, maintenant.minusDays(12), "35.00", StatutInfraction.PAYEE, null);
        infraction("NP-123-QR", null, descartesA, null, null, agent,
                MotifInfraction.AUTRE, maintenant.minusDays(20), "35.00", StatutInfraction.EMISE,
                "Véhicule stationné en travers de deux places.");
        infraction("ST-456-UV", null, gareB, place(gareB, "B09"), null, agent,
                MotifInfraction.AUCUN_STATIONNEMENT, maintenant.minusDays(40), "35.00", StatutInfraction.PAYEE, null);

        log.info("Données de test chargées : {} parkings, {} places, {} infractions", parkingRepository.count(),
                placeRepository.count(), infractionRepository.count());
    }

    private Place place(Zone zone, String numero) {
        return placeRepository.findByZoneIdOrderByNumeroAsc(zone.getId()).stream()
                .filter(place -> place.getNumero().equals(numero))
                .findFirst()
                .orElseThrow();
    }

    private void infraction(String immatriculation, Vehicule vehicule, Zone zone, Place place,
                            Stationnement stationnement, Utilisateur agent, MotifInfraction motif,
                            LocalDateTime date, String montant, StatutInfraction statut, String commentaire) {
        Infraction infraction = new Infraction(immatriculation, vehicule, zone, place, stationnement, agent, motif, date);
        infraction.setMontant(new BigDecimal(montant));
        infraction.setStatut(statut);
        infraction.setCommentaire(commentaire);
        // Infractions déjà acceptées par l'API de verbalisation à distance (US13).
        infraction.nouvelleTentative(date.plusSeconds(2));
        infraction.marquerTransmise(String.format("SIMU-AVIS-%d-9%05d", date.getYear(), infractionRepository.count() + 1));
        infractionRepository.save(infraction);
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
