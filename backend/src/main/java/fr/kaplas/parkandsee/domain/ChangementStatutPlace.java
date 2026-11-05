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

/**
 * US12 - Changement de statut d'une place : la place prend {@code statut} à {@code dateChangement} et le garde
 * jusqu'au changement suivant. L'historique d'une place se lit en enchaînant ses changements ; il complète les
 * relevés par zone ({@link ReleveOccupation}), qui ne disent pas quelle place était prise.
 *
 * Enregistré par {@code OccupationService.changerStatut}, à chaque fois que {@code place.statut} change.
 *
 * Index : (place, date) pour lire l'historique d'une place sur une période.
 */
@Entity
@Table(name = "changement_statut_place",
        indexes = @Index(name = "idx_changement_statut_place", columnList = "place_id, date_changement"))
public class ChangementStatutPlace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    /** Instant du changement, à la seconde. */
    @Column(name = "date_changement", nullable = false)
    private LocalDateTime dateChangement;

    /** Le statut pris par la place à cet instant. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutPlace statut;

    protected ChangementStatutPlace() {
    }

    public ChangementStatutPlace(Place place, LocalDateTime dateChangement, StatutPlace statut) {
        this.place = place;
        this.dateChangement = dateChangement;
        this.statut = statut;
    }

    public Long getId() { return id; }
    public Place getPlace() { return place; }
    public LocalDateTime getDateChangement() { return dateChangement; }
    public StatutPlace getStatut() { return statut; }
}
