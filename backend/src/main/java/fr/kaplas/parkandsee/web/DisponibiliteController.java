package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.service.DisponibiliteService;
import fr.kaplas.parkandsee.web.dto.DisponibiliteParkingDto;
import fr.kaplas.parkandsee.web.dto.DisponibiliteZoneDto;
import fr.kaplas.parkandsee.web.dto.PlaceDetailDto;
import fr.kaplas.parkandsee.web.dto.PlaceDto;
import fr.kaplas.parkandsee.web.dto.VehiculeDto;
import org.springframework.web.bind.annotation.GetMapping;
import fr.kaplas.parkandsee.domain.GabaritVehicule;
import fr.kaplas.parkandsee.web.dto.GabaritDto;
import java.util.Arrays;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** US1 - API de disponibilité des places. */
@RestController
@RequestMapping("/api")
public class DisponibiliteController {

    private final DisponibiliteService disponibiliteService;

    public DisponibiliteController(DisponibiliteService disponibiliteService) {
        this.disponibiliteService = disponibiliteService;
    }

    /**
     * GET /api/parkings?lat=48.85&lon=2.35&type=PMR : parkings et places libres, triés par distance si la
     * position est donnée ; avec {@code type}, seules les places de ce type sont comptées.
     */
    @GetMapping("/parkings")
    public List<DisponibiliteParkingDto> parkings(@RequestParam(name = "lat", required = false) Double latitude,
                                                  @RequestParam(name = "lon", required = false) Double longitude,
                                                  @RequestParam(required = false) TypePlace type) {
        return disponibiliteService.listerParkings(latitude, longitude, type);
    }

    /** GET /api/parkings/{id} : un parking (nom, tarif, places libres). */
    @GetMapping("/parkings/{parkingId}")
    public DisponibiliteParkingDto parking(@PathVariable Long parkingId) {
        return disponibiliteService.trouverParking(parkingId);
    }

    /** GET /api/parkings/{id}/zones : zones du parking avec leurs places libres. */
    @GetMapping("/parkings/{parkingId}/zones")
    public List<DisponibiliteZoneDto> zones(@PathVariable Long parkingId) {
        return disponibiliteService.listerZones(parkingId);
    }

    /**
     * GET /api/zones/{id}/places?statut=LIBRE : places d'une zone (libres / occupées), avec leurs dimensions.
     * US3 : "compatibilite" dit si la place est adaptée au véhicule du conducteur (ADAPTEE, TROP_COURTE,
     * TROP_ETROITE, TROP_BASSE) ; null si les dimensions du véhicule ne sont pas connues. Avec {@code gabarit}
     * (PETIT, MOYEN, GRAND, TRES_GRAND, TRES_HAUT, MOTO), les places sont comparées au gabarit choisi.
     */
    @GetMapping("/zones/{zoneId}/places")
    public List<PlaceDto> places(@PathVariable Long zoneId,
                                 @RequestParam(required = false) StatutPlace statut,
                                 @RequestParam(required = false) GabaritVehicule gabarit) {
        return disponibiliteService.listerPlaces(zoneId, statut, gabarit);
    }

    /** GET /api/gabarits : les gabarits de véhicule à choisir avant de chercher une place. */
    @GetMapping("/gabarits")
    public List<GabaritDto> gabarits() {
        return Arrays.stream(GabaritVehicule.values()).map(GabaritDto::depuis).toList();
    }

    /** GET /api/vehicule : le véhicule du conducteur et son gabarit (US3) ; 404 s'il n'est pas connu. */
    @GetMapping("/vehicule")
    public VehiculeDto vehicule() {
        return disponibiliteService.trouverVehicule();
    }

    /** GET /api/places/{id} : une place avec sa zone, son parking et le tarif horaire. */
    @GetMapping("/places/{placeId}")
    public PlaceDetailDto place(@PathVariable Long placeId) {
        return disponibiliteService.trouverPlace(placeId);
    }
}
