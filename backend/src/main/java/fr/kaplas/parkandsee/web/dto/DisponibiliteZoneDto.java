package fr.kaplas.parkandsee.web.dto;

public record DisponibiliteZoneDto(
        Long id,
        String code,
        String nom,
        Integer niveau,
        long nbPlaces,
        long nbPlacesLibres) {
}
