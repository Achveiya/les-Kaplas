package fr.kaplas.parkandsee.domain;

/**
 * US3 - Une place est-elle adaptée aux dimensions d'un véhicule ? Si elle ne l'est pas, la valeur dit pourquoi.
 */
public enum CompatibilitePlace {
    ADAPTEE,
    TROP_COURTE,
    TROP_ETROITE,
    TROP_BASSE;

    /**
     * Compare les dimensions de la place à celles du véhicule : la place est adaptée si elle est au moins aussi
     * longue et aussi large que lui, et si sa hauteur maximale (quand elle en a une) le laisse passer.
     *
     * @return null si les dimensions du véhicule ou de la place ne sont pas renseignées : rien n'est affirmé
     */
    public static CompatibilitePlace entre(Place place, Vehicule vehicule) {
        if (vehicule == null || vehicule.getLongueur() == null || vehicule.getLargeur() == null
                || place.getLongueur() == null || place.getLargeur() == null) {
            return null;
        }
        if (place.getLongueur() < vehicule.getLongueur()) return TROP_COURTE;
        if (place.getLargeur() < vehicule.getLargeur()) return TROP_ETROITE;
        if (place.getHauteurMax() != null && vehicule.getHauteur() != null
                && place.getHauteurMax() < vehicule.getHauteur()) {
            return TROP_BASSE;
        }
        return ADAPTEE;
    }
}
