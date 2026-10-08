package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.CompteurPlaces;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.web.dto.DisponibiliteParkingDto;
import fr.kaplas.parkandsee.web.dto.DisponibiliteZoneDto;
import fr.kaplas.parkandsee.web.dto.PlaceDetailDto;
import fr.kaplas.parkandsee.web.dto.PlaceDto;
import fr.kaplas.parkandsee.web.dto.VehiculeDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** US1 - Localiser une place : disponibilités lues en temps réel depuis le statut des places. */
@Service
@Transactional(readOnly = true)
public class DisponibiliteService {

    private static final double RAYON_TERRE_METRES = 6_371_000;

    private final ParkingRepository parkingRepository;
    private final ZoneRepository zoneRepository;
    private final PlaceRepository placeRepository;
    private final VehiculeRepository vehiculeRepository;

    public DisponibiliteService(ParkingRepository parkingRepository, ZoneRepository zoneRepository,
                                PlaceRepository placeRepository, VehiculeRepository vehiculeRepository) {
        this.parkingRepository = parkingRepository;
        this.zoneRepository = zoneRepository;
        this.placeRepository = placeRepository;
        this.vehiculeRepository = vehiculeRepository;
    }

    /**
     * Tous les parkings avec leur nombre de places libres, éventuellement limité à un type de place
     * (ex. PMR). Si la position du conducteur est fournie, la distance est calculée et les parkings
     * sont triés du plus proche au plus éloigné.
     */
    public List<DisponibiliteParkingDto> listerParkings(Double latitude, Double longitude, TypePlace type) {
        Set<TypePlace> types = type == null ? EnumSet.allOf(TypePlace.class) : EnumSet.of(type);
        Map<Long, CompteurPlaces> compteurs = indexer(placeRepository.compterParParking(StatutPlace.LIBRE, types));
        boolean avecPosition = latitude != null && longitude != null;

        List<DisponibiliteParkingDto> parkings = parkingRepository.findAll().stream()
                .map(parking -> versDto(parking, compteurs.get(parking.getId()),
                        avecPosition ? distanceMetres(latitude, longitude, parking) : null))
                .collect(Collectors.toList());

        if (avecPosition) {
            parkings.sort(Comparator.comparing(DisponibiliteParkingDto::distanceMetres));
        }
        return parkings;
    }

    /** Un parking avec son nombre de places libres (en-tête de la fiche place). */
    public DisponibiliteParkingDto trouverParking(Long parkingId) {
        Parking parking = parkingRepository.findById(parkingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Parking introuvable : " + parkingId));
        Map<Long, CompteurPlaces> compteurs = indexer(
                placeRepository.compterParParking(StatutPlace.LIBRE, EnumSet.allOf(TypePlace.class)));
        return versDto(parking, compteurs.get(parkingId), null);
    }

    /** Les zones d'un parking (par niveau) avec leur nombre de places libres. */
    public List<DisponibiliteZoneDto> listerZones(Long parkingId) {
        if (!parkingRepository.existsById(parkingId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Parking introuvable : " + parkingId);
        }
        Map<Long, CompteurPlaces> compteurs = indexer(placeRepository.compterParZone(parkingId, StatutPlace.LIBRE));

        return zoneRepository.findByParkingIdOrderByNiveauAscCodeAsc(parkingId).stream()
                .map(zone -> versDto(zone, compteurs.get(zone.getId())))
                .toList();
    }

    /**
     * Les places d'une zone (libres et occupées, pour la carte), éventuellement filtrées par statut.
     * US3 : chaque place porte ses dimensions et dit si elle est adaptée au véhicule du conducteur.
     */
    public List<PlaceDto> listerPlaces(Long zoneId, StatutPlace statut) {
        if (!zoneRepository.existsById(zoneId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Zone introuvable : " + zoneId);
        }
        var places = statut == null
                ? placeRepository.findByZoneIdOrderByNumeroAsc(zoneId)
                : placeRepository.findByZoneIdAndStatutOrderByNumeroAsc(zoneId, statut);
        Vehicule vehicule = vehiculeDuConducteur().orElse(null);
        return places.stream().map(place -> PlaceDto.depuis(place, vehicule)).toList();
    }

    /** US3 - Le véhicule du conducteur et son gabarit ; 404 s'il n'est pas connu. */
    public VehiculeDto trouverVehicule() {
        return vehiculeDuConducteur().map(VehiculeDto::depuis)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aucun véhicule n'est renseigné."));
    }

    /**
     * Le véhicule auquel les places sont comparées : tant que les comptes n'ont pas leurs véhicules, c'est le
     * véhicule de test utilisé pour tous les stationnements (voir PaiementService).
     */
    private Optional<Vehicule> vehiculeDuConducteur() {
        return vehiculeRepository.findByImmatriculation(PaiementService.IMMATRICULATION_TEST);
    }

    /** Une place avec sa zone, son parking et le tarif appliqué (récapitulatif avant paiement, US2). */
    public PlaceDetailDto trouverPlace(Long placeId) {
        Place place = placeRepository.findById(placeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Place introuvable : " + placeId));
        Zone zone = place.getZone();
        Parking parking = zone.getParking();
        return new PlaceDetailDto(place.getId(), place.getNumero(), place.getType(), place.getStatut(),
                zone.getCode(), zone.getNiveau(), parking.getId(), parking.getNom(), parking.getAdresse(),
                parking.getTarifHoraire());
    }

    private static Map<Long, CompteurPlaces> indexer(List<CompteurPlaces> compteurs) {
        return compteurs.stream().collect(Collectors.toMap(CompteurPlaces::getCle, Function.identity()));
    }

    private static DisponibiliteParkingDto versDto(Parking parking, CompteurPlaces compteur, Long distance) {
        return new DisponibiliteParkingDto(parking.getId(), parking.getNom(), parking.getAdresse(),
                parking.getLatitude(), parking.getLongitude(), parking.getTarifHoraire(),
                total(compteur), libres(compteur), distance);
    }

    private static DisponibiliteZoneDto versDto(Zone zone, CompteurPlaces compteur) {
        return new DisponibiliteZoneDto(zone.getId(), zone.getCode(), zone.getNom(), zone.getNiveau(),
                total(compteur), libres(compteur));
    }

    private static long total(CompteurPlaces compteur) {
        return compteur == null ? 0 : compteur.getTotal();
    }

    private static long libres(CompteurPlaces compteur) {
        return compteur == null ? 0 : compteur.getLibres();
    }

    /** Distance à vol d'oiseau (formule de haversine). */
    static long distanceMetres(double latitude, double longitude, Parking parking) {
        double dLat = Math.toRadians(parking.getLatitude() - latitude);
        double dLon = Math.toRadians(parking.getLongitude() - longitude);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(latitude)) * Math.cos(Math.toRadians(parking.getLatitude()))
                * Math.pow(Math.sin(dLon / 2), 2);
        return Math.round(2 * RAYON_TERRE_METRES * Math.asin(Math.sqrt(a)));
    }
}
