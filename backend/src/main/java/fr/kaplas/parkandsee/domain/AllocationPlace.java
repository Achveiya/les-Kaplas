package fr.kaplas.parkandsee.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * SCRUM-26 - Allocation d'une place à un employé du parking, par un gestionnaire, pour une période donnée.
 *
 * Une place n'a qu'une allocation à la fois : deux allocations non révoquées d'une même place ne se chevauchent pas
 * (vérifié par {@code AllocationService}). Le statut n'est pas stocké : il se déduit des dates et de la révocation
 * ({@link #statutA(LocalDateTime)}), si bien qu'une allocation passe toute seule de « à venir » à « en cours » puis
 * « terminée » sans traitement planifié.
 *
 * Index : (place, début, fin) pour chercher les chevauchements ; (employé, début) pour les allocations d'un employé.
 */
@Entity
@Table(name = "allocation_place",
        indexes = {
                @Index(name = "idx_allocation_place_periode", columnList = "place_id, debut, fin"),
                @Index(name = "idx_allocation_employe", columnList = "employe_id, debut")
        })
public class AllocationPlace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    /** L'employé à qui la place est allouée : un compte agent ou gestionnaire, pas un conducteur. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employe_id", nullable = false)
    private Utilisateur employe;

    /** Le gestionnaire qui a fait l'allocation. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attribuee_par_id", nullable = false)
    private Utilisateur attribueePar;

    /** Début de la période d'allocation (incluse). */
    @Column(nullable = false)
    private LocalDateTime debut;

    /** Fin de la période d'allocation (exclue) : à l'heure exacte, l'allocation est terminée. */
    @Column(nullable = false)
    private LocalDateTime fin;

    @Column(name = "cree_le", nullable = false)
    private LocalDateTime creeLe;

    /** Date de la révocation par le gestionnaire ; null tant qu'elle n'a pas été révoquée. */
    @Column(name = "revoquee_le")
    private LocalDateTime revoqueeLe;

    /** Quand l'employé a été prévenu de l'allocation ; null si la notification n'a pas pu être envoyée. */
    @Column(name = "notifiee_le")
    private LocalDateTime notifieeLe;

    protected AllocationPlace() {
    }

    public AllocationPlace(Place place, Utilisateur employe, Utilisateur attribueePar,
                           LocalDateTime debut, LocalDateTime fin, LocalDateTime creeLe) {
        this.place = place;
        this.employe = employe;
        this.attribueePar = attribueePar;
        this.debut = debut;
        this.fin = fin;
        this.creeLe = creeLe;
    }

    public Long getId() { return id; }
    public Place getPlace() { return place; }
    public Utilisateur getEmploye() { return employe; }
    public Utilisateur getAttribueePar() { return attribueePar; }
    public LocalDateTime getDebut() { return debut; }
    public LocalDateTime getFin() { return fin; }
    public LocalDateTime getCreeLe() { return creeLe; }
    public LocalDateTime getRevoqueeLe() { return revoqueeLe; }
    public LocalDateTime getNotifieeLe() { return notifieeLe; }

    /** Le statut à un instant donné : révoquée, sinon selon la position de l'instant dans la période. */
    public StatutAllocation statutA(LocalDateTime maintenant) {
        if (revoqueeLe != null) return StatutAllocation.REVOQUEE;
        if (!maintenant.isBefore(fin)) return StatutAllocation.TERMINEE;
        if (maintenant.isBefore(debut)) return StatutAllocation.A_VENIR;
        return StatutAllocation.EN_COURS;
    }

    /** Le gestionnaire retire l'allocation avant sa fin. */
    public void revoquer(LocalDateTime maintenant) {
        this.revoqueeLe = maintenant;
    }

    /** L'employé a été prévenu de l'allocation. */
    public void marquerNotifiee(LocalDateTime maintenant) {
        this.notifieeLe = maintenant;
    }
}
