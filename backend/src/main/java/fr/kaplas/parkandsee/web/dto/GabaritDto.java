package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.GabaritVehicule;

import java.util.List;

/** Un gabarit de véhicule proposé au conducteur : code, libellé, modèles d'exemple et dimensions types (m). */
public record GabaritDto(String code, String libelle, List<String> exemples, double longueur, double largeur,
                         double hauteur) {

    public static GabaritDto depuis(GabaritVehicule gabarit) {
        return new GabaritDto(gabarit.name(), gabarit.getLibelle(), gabarit.getExemples(), gabarit.getLongueur(),
                gabarit.getLargeur(), gabarit.getHauteur());
    }
}
