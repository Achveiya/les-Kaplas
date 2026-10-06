package fr.kaplas.parkandsee.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "zone", uniqueConstraints = @UniqueConstraint(columnNames = {"parking_id", "code"}))
public class Zone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Code court affiché à l'usager, ex. "A", "B2". */
    @Column(nullable = false, length = 10)
    private String code;

    @Column(nullable = false, length = 100)
    private String nom;

    /** Niveau du parking (0 = rez-de-chaussée, -1 = premier sous-sol...) pour le plan (US6). */
    @Column(nullable = false)
    private Integer niveau;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parking_id", nullable = false)
    private Parking parking;

    protected Zone() {
    }

    public Zone(Parking parking, String code, String nom, Integer niveau) {
        this.parking = parking;
        this.code = code;
        this.nom = nom;
        this.niveau = niveau;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public Integer getNiveau() { return niveau; }
    public void setNiveau(Integer niveau) { this.niveau = niveau; }
    public Parking getParking() { return parking; }
    public void setParking(Parking parking) { this.parking = parking; }
}
