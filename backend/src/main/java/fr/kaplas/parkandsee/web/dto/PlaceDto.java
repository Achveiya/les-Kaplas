package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;

public record PlaceDto(
        Long id,
        String numero,
        TypePlace type,
        StatutPlace statut,
        Double longueur,
        Double largeur,
        Double hauteurMax,
        Integer positionX,
        Integer positionY) {

    public static PlaceDto depuis(Place place) {
        return new PlaceDto(place.getId(), place.getNumero(), place.getType(), place.getStatut(),
                place.getLongueur(), place.getLargeur(), place.getHauteurMax(),
                place.getPositionX(), place.getPositionY());
    }
}
