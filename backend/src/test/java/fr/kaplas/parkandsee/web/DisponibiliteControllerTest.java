package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.service.PaiementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chaque test est annulé à la fin (@Transactional) : il ne laisse aucune donnée aux autres classes de test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DisponibiliteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ParkingRepository parkingRepository;

    @Autowired
    private ZoneRepository zoneRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private VehiculeRepository vehiculeRepository;

    private Parking proche;
    private Parking loin;
    private Zone zoneA;
    private Zone zoneB;

    @BeforeEach
    void preparerDonnees() {
        placeRepository.deleteAll();
        zoneRepository.deleteAll();
        parkingRepository.deleteAll();

        proche = parkingRepository.save(new Parking("Proche", "1 rue A", 48.8566, 2.3522, BigDecimal.ONE));
        loin = parkingRepository.save(new Parking("Loin", "2 rue B", 48.9000, 2.4000, BigDecimal.ONE));
        parkingRepository.save(new Parking("Vide", "3 rue C", 49.5000, 2.5000, BigDecimal.ONE));

        zoneB = zoneRepository.save(new Zone(proche, "B", "Zone B", -1));
        zoneA = zoneRepository.save(new Zone(proche, "A", "Zone A", 0));
        Zone zoneLoin = zoneRepository.save(new Zone(loin, "A", "Zone A", 0));

        place(zoneA, "A02", StatutPlace.OCCUPEE);
        place(zoneA, "A01", StatutPlace.LIBRE);
        place(zoneA, "A03", StatutPlace.LIBRE);
        place(zoneB, "B01", StatutPlace.HORS_SERVICE);
        place(zoneLoin, "A01", StatutPlace.LIBRE);
        place(zoneLoin, "A02", StatutPlace.LIBRE, TypePlace.PMR);
    }

    @Test
    void listeLesParkingsAvecLeurNombreDePlacesLibres() throws Exception {
        mockMvc.perform(get("/api/parkings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[?(@.nom == 'Proche')].nbPlaces").value(contains(4)))
                .andExpect(jsonPath("$[?(@.nom == 'Proche')].nbPlacesLibres").value(contains(2)))
                .andExpect(jsonPath("$[?(@.nom == 'Vide')].nbPlaces").value(contains(0)))
                .andExpect(jsonPath("$[0].distanceMetres").doesNotExist());
    }

    @Test
    void trieLesParkingsParDistanceQuandLaPositionEstFournie() throws Exception {
        mockMvc.perform(get("/api/parkings").param("lat", "48.9001").param("lon", "2.4001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nom").value(contains("Loin", "Proche", "Vide")))
                .andExpect(jsonPath("$[0].distanceMetres").value(13));
    }

    @Test
    void neCompteQueLesPlacesDuTypeDemande() throws Exception {
        mockMvc.perform(get("/api/parkings").param("type", "PMR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nom == 'Loin')].nbPlaces").value(contains(1)))
                .andExpect(jsonPath("$[?(@.nom == 'Loin')].nbPlacesLibres").value(contains(1)))
                .andExpect(jsonPath("$[?(@.nom == 'Proche')].nbPlacesLibres").value(contains(0)));
    }

    @Test
    void renvoieUnParkingAvecSonTarif() throws Exception {
        mockMvc.perform(get("/api/parkings/{id}", proche.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Proche"))
                .andExpect(jsonPath("$.tarifHoraire").value(1))
                .andExpect(jsonPath("$.nbPlaces").value(4))
                .andExpect(jsonPath("$.nbPlacesLibres").value(2));

        mockMvc.perform(get("/api/parkings/{id}", 999_999)).andExpect(status().isNotFound());
    }

    @Test
    void listeLesZonesDUnParkingParNiveau() throws Exception {
        mockMvc.perform(get("/api/parkings/{id}/zones", proche.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code").value(contains("B", "A")))
                .andExpect(jsonPath("$[1].nbPlaces").value(3))
                .andExpect(jsonPath("$[1].nbPlacesLibres").value(2))
                .andExpect(jsonPath("$[0].nbPlacesLibres").value(0));
    }

    @Test
    void listeLesPlacesDUneZoneAvecLeurStatut() throws Exception {
        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].numero").value(contains("A01", "A02", "A03")))
                .andExpect(jsonPath("$[1].statut").value("OCCUPEE"))
                .andExpect(jsonPath("$[0].longueur").value(5.0));
    }

    @Test
    void filtreLesPlacesLibres() throws Exception {
        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()).param("statut", "LIBRE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].numero").value(contains("A01", "A03")));
    }

    @Test
    void renvoie404PourUnParkingOuUneZoneInconnus() throws Exception {
        mockMvc.perform(get("/api/parkings/{id}/zones", 999_999)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/zones/{id}/places", 999_999)).andExpect(status().isNotFound());
    }

    @Test
    void afficheLaLongueurEtLaLargeurDeChaquePlace() throws Exception {
        place(zoneB, "B02", StatutPlace.LIBRE, TypePlace.MOTO, 2.2, 1.2, 1.9);

        mockMvc.perform(get("/api/zones/{id}/places", zoneB.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero == 'B01')].longueur").value(contains(5.0)))
                .andExpect(jsonPath("$[?(@.numero == 'B01')].largeur").value(contains(2.5)))
                .andExpect(jsonPath("$[?(@.numero == 'B02')].longueur").value(contains(2.2)))
                .andExpect(jsonPath("$[?(@.numero == 'B02')].largeur").value(contains(1.2)))
                .andExpect(jsonPath("$[?(@.numero == 'B02')].hauteurMax").value(contains(1.9)));
    }

    @Test
    void indiqueQuUnePlaceAssezGrandeEstAdapteeAuVehicule() throws Exception {
        vehicule(4.2, 1.8, 1.5);
        // Aussi longue et aussi large que le véhicule, à la limite : elle reste adaptée.
        place(zoneA, "A04", StatutPlace.LIBRE, TypePlace.STANDARD, 4.2, 1.8, 1.5);

        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero == 'A01')].compatibilite").value(contains("ADAPTEE")))
                .andExpect(jsonPath("$[?(@.numero == 'A04')].compatibilite").value(contains("ADAPTEE")));
    }

    @Test
    void indiqueQuUnePlaceTropPetiteNEstPasAdapteeEtPourquoi() throws Exception {
        vehicule(4.2, 1.8, 1.5);
        place(zoneA, "A04", StatutPlace.LIBRE, TypePlace.MOTO, 2.2, 1.2, null);
        place(zoneA, "A05", StatutPlace.LIBRE, TypePlace.STANDARD, 5.0, 1.7, null);
        place(zoneA, "A06", StatutPlace.LIBRE, TypePlace.STANDARD, 5.0, 2.5, 1.4);

        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()).param("statut", "LIBRE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero == 'A04')].compatibilite").value(contains("TROP_COURTE")))
                .andExpect(jsonPath("$[?(@.numero == 'A05')].compatibilite").value(contains("TROP_ETROITE")))
                .andExpect(jsonPath("$[?(@.numero == 'A06')].compatibilite").value(contains("TROP_BASSE")))
                // Une autre place libre et adaptée reste proposée dans la même zone.
                .andExpect(jsonPath("$[?(@.compatibilite == 'ADAPTEE')].numero").value(contains("A01", "A03")));
    }

    @Test
    void compareLesPlacesAuGabaritChoisiParLeConducteur() throws Exception {
        // Aucun véhicule connu (sans compte) : le gabarit choisi suffit.
        place(zoneA, "A04", StatutPlace.LIBRE, TypePlace.MOTO, 2.2, 1.2, null);
        place(zoneA, "A06", StatutPlace.LIBRE, TypePlace.STANDARD, 5.0, 2.5, 1.9);

        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()).param("gabarit", "MOYEN"))
                .andExpect(jsonPath("$[?(@.numero == 'A04')].compatibilite").value(contains("TROP_COURTE")))
                .andExpect(jsonPath("$[?(@.numero == 'A06')].compatibilite").value(contains("ADAPTEE")));
        // Un utilitaire haut ne passe pas sous 1,90 m ; une moto tient sur la place moto.
        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()).param("gabarit", "TRES_HAUT"))
                .andExpect(jsonPath("$[?(@.numero == 'A06')].compatibilite").value(contains("TROP_BASSE")));
        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()).param("gabarit", "MOTO"))
                .andExpect(jsonPath("$[?(@.numero == 'A04')].compatibilite").value(contains("ADAPTEE")));
    }

    @Test
    void listeLesGabaritsAvecDesExemplesDeModeles() throws Exception {
        mockMvc.perform(get("/api/gabarits"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code").value(contains("PETIT", "MOYEN", "GRAND", "TRES_GRAND", "TRES_HAUT", "MOTO")))
                .andExpect(jsonPath("$[?(@.code == 'MOYEN')].exemples[0]").value(contains("Clio")));
    }

    @Test
    void neDitRienDeLaCompatibiliteSansLesDimensionsDuVehicule() throws Exception {
        // Aucun véhicule connu.
        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].compatibilite").value(nullValue()));
        mockMvc.perform(get("/api/vehicule")).andExpect(status().isNotFound());

        // Un véhicule connu, mais sans dimensions.
        vehicule(null, null, null);
        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].compatibilite").value(nullValue()));
    }

    @Test
    void renvoieLeVehiculeDuConducteurAvecSonGabarit() throws Exception {
        vehicule(4.2, 1.8, 1.5);

        mockMvc.perform(get("/api/vehicule"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.immatriculation").value(PaiementService.IMMATRICULATION_TEST))
                .andExpect(jsonPath("$.type").value("VOITURE"))
                .andExpect(jsonPath("$.longueur").value(4.2))
                .andExpect(jsonPath("$.largeur").value(1.8))
                .andExpect(jsonPath("$.hauteur").value(1.5));
    }

    @Test
    void renvoie400PourUnStatutInvalide() throws Exception {
        mockMvc.perform(get("/api/zones/{id}/places", zoneA.getId()).param("statut", "INCONNU"))
                .andExpect(status().isBadRequest());
    }

    private void place(Zone zone, String numero, StatutPlace statut) {
        place(zone, numero, statut, TypePlace.STANDARD);
    }

    private void place(Zone zone, String numero, StatutPlace statut, TypePlace type) {
        place(zone, numero, statut, type, 5.0, 2.5, null);
    }

    private void place(Zone zone, String numero, StatutPlace statut, TypePlace type,
                       Double longueur, Double largeur, Double hauteurMax) {
        Place place = new Place(zone, numero, type, longueur, largeur, hauteurMax);
        place.setStatut(statut);
        placeRepository.save(place);
    }

    /** Le véhicule du conducteur, avec son gabarit en mètres (null = dimension non renseignée). */
    private void vehicule(Double longueur, Double largeur, Double hauteur) {
        Vehicule vehicule = new Vehicule(PaiementService.IMMATRICULATION_TEST, TypeVehicule.VOITURE, null);
        vehicule.setLongueur(longueur);
        vehicule.setLargeur(largeur);
        vehicule.setHauteur(hauteur);
        vehiculeRepository.save(vehicule);
    }
}
