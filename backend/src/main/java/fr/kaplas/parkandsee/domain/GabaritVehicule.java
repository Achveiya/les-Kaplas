package fr.kaplas.parkandsee.domain;

import java.util.List;

/**
 * Gabarit du véhicule choisi par le conducteur avant de chercher une place (comme sur Zenpark ou Onepark) : il n'a
 * pas besoin de connaître ses dimensions, seulement de reconnaître son modèle. Chaque gabarit porte des dimensions
 * types (en mètres, arrondies vers le haut) auxquelles chaque place est comparée ({@link CompatibilitePlace}).
 * Utile aussi sans compte, ou quand le conducteur conduit un autre véhicule que le sien.
 */
public enum GabaritVehicule {
    PETIT("Petit", List.of("Polo", "Twingo", "Yaris"), TypeVehicule.VOITURE, 4.10, 1.75, 1.55),
    MOYEN("Moyen", List.of("Clio", "208", "Golf"), TypeVehicule.VOITURE, 4.30, 1.80, 1.55),
    GRAND("Grand", List.of("3008", "5008", "Model 3"), TypeVehicule.VOITURE, 4.75, 1.90, 1.70),
    TRES_GRAND("Très grand", List.of("Model Y", "Cayenne", "X5"), TypeVehicule.VOITURE, 4.95, 2.00, 1.80),
    TRES_HAUT("Très haut (≥ 2 m)", List.of("Trafic", "Transit", "Master"), TypeVehicule.UTILITAIRE, 4.99, 2.00, 2.50),
    MOTO("Moto", List.of("Moto", "Scooter"), TypeVehicule.MOTO, 2.20, 0.90, 1.40);

    private final String libelle;
    private final List<String> exemples;
    private final TypeVehicule type;
    private final double longueur;
    private final double largeur;
    private final double hauteur;

    GabaritVehicule(String libelle, List<String> exemples, TypeVehicule type, double longueur, double largeur, double hauteur) {
        this.libelle = libelle;
        this.exemples = exemples;
        this.type = type;
        this.longueur = longueur;
        this.largeur = largeur;
        this.hauteur = hauteur;
    }

    /** Un véhicule de ces dimensions, seulement pour la comparaison avec les places (jamais enregistré). */
    public Vehicule commeVehicule() {
        Vehicule vehicule = new Vehicule(null, type, null);
        vehicule.setLongueur(longueur);
        vehicule.setLargeur(largeur);
        vehicule.setHauteur(hauteur);
        return vehicule;
    }

    public String getLibelle() { return libelle; }
    public List<String> getExemples() { return exemples; }
    public TypeVehicule getType() { return type; }
    public double getLongueur() { return longueur; }
    public double getLargeur() { return largeur; }
    public double getHauteur() { return hauteur; }
}
