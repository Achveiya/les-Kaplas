package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Vehicule;

/** Le véhicule du conducteur et son gabarit, en mètres ; une dimension non renseignée vaut null. */
public record VehiculeDto(String immatriculation, TypeVehicule type, Double longueur, Double largeur, Double hauteur) {

    public static VehiculeDto depuis(Vehicule vehicule) {
        return new VehiculeDto(vehicule.getImmatriculation(), vehicule.getType(),
                vehicule.getLongueur(), vehicule.getLargeur(), vehicule.getHauteur());
    }
}
