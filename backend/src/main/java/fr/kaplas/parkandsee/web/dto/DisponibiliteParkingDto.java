package fr.kaplas.parkandsee.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;

/** Un parking et son nombre de places libres ; {@code distanceMetres} n'est renseigné que si la position est fournie. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DisponibiliteParkingDto(
        Long id,
        String nom,
        String adresse,
        Double latitude,
        Double longitude,
        BigDecimal tarifHoraire,
        long nbPlaces,
        long nbPlacesLibres,
        Long distanceMetres) {
}
