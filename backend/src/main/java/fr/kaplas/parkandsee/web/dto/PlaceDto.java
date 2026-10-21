package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.CompatibilitePlace;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.Vehicule;

public record PlaceDto(
        Long id,
        String numero,
        TypePlace type,
        StatutPlace statut,
        Double longueur,
        Double largeur,
        Double hauteurMax,
        Integer positionX,
        Integer positionY,
        CompatibilitePlace compatibilite) {

    /**
     * @param vehicule le véhicule du conducteur, pour dire si la place lui est adaptée (US3) ; null s'il est inconnu
     */
    public static PlaceDto depuis(Place place, Vehicule vehicule) {
        return depuis(place, vehicule, place.getStatut());
    }

    /** @param statut le statut montré aux usagers (« réservée » pour une place allouée à un employé, SCRUM-65) */
    public static PlaceDto depuis(Place place, Vehicule vehicule, StatutPlace statut) {
        return new PlaceDto(place.getId(), place.getNumero(), place.getType(), statut,
                place.getLongueur(), place.getLargeur(), place.getHauteurMax(),
                place.getPositionX(), place.getPositionY(), CompatibilitePlace.entre(place, vehicule));
    }
}
