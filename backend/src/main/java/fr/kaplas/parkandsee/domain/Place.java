package fr.kaplas.parkandsee.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "place",
        uniqueConstraints = @UniqueConstraint(columnNames = {"zone_id", "numero"}),
        indexes = @Index(name = "idx_place_zone_statut", columnList = "zone_id, statut"))
public class Place {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TypePlace type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutPlace statut = StatutPlace.LIBRE;

    /** Dimensions en mètres (US3). La hauteur est null pour une place sans limite de hauteur. */
    @Column(nullable = false)
    private Double longueur;

    @Column(nullable = false)
    private Double largeur;

    @Column(name = "hauteur_max")
    private Double hauteurMax;

    /** Position de la place sur le plan du niveau (US6), en unités du plan. */
    @Column(name = "position_x")
    private Integer positionX;

    @Column(name = "position_y")
    private Integer positionY;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "zone_id", nullable = false)
    private Zone zone;

    protected Place() {
    }

    public Place(Zone zone, String numero, TypePlace type, Double longueur, Double largeur, Double hauteurMax) {
        this.zone = zone;
        this.numero = numero;
        this.type = type;
        this.longueur = longueur;
        this.largeur = largeur;
        this.hauteurMax = hauteurMax;
    }

    public Long getId() { return id; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public TypePlace getType() { return type; }
    public void setType(TypePlace type) { this.type = type; }
    public StatutPlace getStatut() { return statut; }
    public void setStatut(StatutPlace statut) { this.statut = statut; }
    public Double getLongueur() { return longueur; }
    public void setLongueur(Double longueur) { this.longueur = longueur; }
    public Double getLargeur() { return largeur; }
    public void setLargeur(Double largeur) { this.largeur = largeur; }
    public Double getHauteurMax() { return hauteurMax; }
    public void setHauteurMax(Double hauteurMax) { this.hauteurMax = hauteurMax; }
    public Integer getPositionX() { return positionX; }
    public Integer getPositionY() { return positionY; }
    public void setPosition(Integer positionX, Integer positionY) {
        this.positionX = positionX;
        this.positionY = positionY;
    }
    public Zone getZone() { return zone; }
    public void setZone(Zone zone) { this.zone = zone; }
}
