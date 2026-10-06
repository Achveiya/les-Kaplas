package fr.kaplas.parkandsee.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "vehicule")
public class Vehicule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 15)
    private String immatriculation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypeVehicule type;

    /** Gabarit du véhicule en mètres (US3 : filtrer les places adaptées). Facultatif. */
    private Double longueur;
    private Double largeur;
    private Double hauteur;

    /** Null pour un véhicule détecté sans compte associé. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proprietaire_id")
    private Utilisateur proprietaire;

    protected Vehicule() {
    }

    public Vehicule(String immatriculation, TypeVehicule type, Utilisateur proprietaire) {
        this.immatriculation = immatriculation;
        this.type = type;
        this.proprietaire = proprietaire;
    }

    public Long getId() { return id; }
    public String getImmatriculation() { return immatriculation; }
    public void setImmatriculation(String immatriculation) { this.immatriculation = immatriculation; }
    public TypeVehicule getType() { return type; }
    public void setType(TypeVehicule type) { this.type = type; }
    public Double getLongueur() { return longueur; }
    public void setLongueur(Double longueur) { this.longueur = longueur; }
    public Double getLargeur() { return largeur; }
    public void setLargeur(Double largeur) { this.largeur = largeur; }
    public Double getHauteur() { return hauteur; }
    public void setHauteur(Double hauteur) { this.hauteur = hauteur; }
    public Utilisateur getProprietaire() { return proprietaire; }
    public void setProprietaire(Utilisateur proprietaire) { this.proprietaire = proprietaire; }
}
