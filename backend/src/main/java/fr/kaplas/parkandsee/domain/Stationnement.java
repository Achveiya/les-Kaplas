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

import java.time.LocalDateTime;

@Entity
@Table(name = "stationnement",
        indexes = @Index(name = "idx_stationnement_statut_fin", columnList = "statut, fin_prevue"))
public class Stationnement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicule_id", nullable = false)
    private Vehicule vehicule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    /** Conducteur connecté ayant payé le stationnement (US16) ; null pour un stationnement payé sans compte. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "utilisateur_id")
    private Utilisateur utilisateur;

    @Column(nullable = false)
    private LocalDateTime debut;

    /** Heure de fin payée : base de l'alerte d'expiration (US4), repoussée par la prolongation (US17). */
    @Column(name = "fin_prevue", nullable = false)
    private LocalDateTime finPrevue;

    @Column(name = "fin_reelle")
    private LocalDateTime finReelle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutStationnement statut = StatutStationnement.EN_COURS;

    protected Stationnement() {
    }

    public Stationnement(Vehicule vehicule, Place place, Utilisateur utilisateur,
                         LocalDateTime debut, LocalDateTime finPrevue) {
        this.vehicule = vehicule;
        this.place = place;
        this.utilisateur = utilisateur;
        this.debut = debut;
        this.finPrevue = finPrevue;
    }

    public Long getId() { return id; }
    public Vehicule getVehicule() { return vehicule; }
    public Place getPlace() { return place; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public LocalDateTime getDebut() { return debut; }
    public LocalDateTime getFinPrevue() { return finPrevue; }
    public void setFinPrevue(LocalDateTime finPrevue) { this.finPrevue = finPrevue; }
    public LocalDateTime getFinReelle() { return finReelle; }
    public void setFinReelle(LocalDateTime finReelle) { this.finReelle = finReelle; }
    public StatutStationnement getStatut() { return statut; }
    public void setStatut(StatutStationnement statut) { this.statut = statut; }
}
