package fr.kaplas.parkandsee.domain;

import jakarta.persistence.*;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "regles_acces")
public class RegleAcces {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "zone_id")
    private Zone zone;

    @Enumerated(EnumType.STRING)
    private TypeVehicule typeVehiculeAutorise; // null = tous types acceptés

    private LocalTime heureDebut; // null = pas de limite
    private LocalTime heureFin;   // null = pas de limite

    @ElementCollection
    @CollectionTable(name = "regles_liste_blanche", joinColumns = @JoinColumn(name = "regle_id"))
    @Column(name = "identifiant")
    private List<String> listeBlanche = new ArrayList<>();

    private boolean active = true;

    public RegleAcces() {}

    public RegleAcces(Zone zone, TypeVehicule typeVehiculeAutorise, LocalTime heureDebut, LocalTime heureFin, List<String> listeBlanche) {
        this.zone = zone;
        this.typeVehiculeAutorise = typeVehiculeAutorise;
        this.heureDebut = heureDebut;
        this.heureFin = heureFin;
        if (listeBlanche != null) {
            this.listeBlanche = listeBlanche;
        }
    }

    public Long getId() { return id; }
    public Zone getZone() { return zone; }
    public void setZone(Zone zone) { this.zone = zone; }
    public TypeVehicule getTypeVehiculeAutorise() { return typeVehiculeAutorise; }
    public void setTypeVehiculeAutorise(TypeVehicule typeVehiculeAutorise) { this.typeVehiculeAutorise = typeVehiculeAutorise; }
    public LocalTime getHeureDebut() { return heureDebut; }
    public void setHeureDebut(LocalTime heureDebut) { this.heureDebut = heureDebut; }
    public LocalTime getHeureFin() { return heureFin; }
    public void setHeureFin(LocalTime heureFin) { this.heureFin = heureFin; }
    public List<String> getListeBlanche() { return listeBlanche; }
    public void setListeBlanche(List<String> listeBlanche) { this.listeBlanche = listeBlanche; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}