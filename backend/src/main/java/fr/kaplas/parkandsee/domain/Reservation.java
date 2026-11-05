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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * US5 - Réservation d'une place à l'avance par un conducteur connecté.
 *
 * Tant qu'elle est confirmée, la place a le statut "réservée" et n'est plus proposée aux autres conducteurs.
 * Le conducteur est attendu de {@code debut} à {@code limitePresentation} : passé cette limite sans paiement,
 * la réservation a expiré. Elle se termine d'une des trois façons de {@link StatutReservation}.
 *
 * Index : (statut, limite de présentation) pour retrouver vite les réservations échues à libérer ;
 * (utilisateur, date de création) pour la liste des réservations d'un conducteur.
 */
@Entity
@Table(name = "reservation",
        indexes = {
                @Index(name = "idx_reservation_statut_limite", columnList = "statut, limite_presentation"),
                @Index(name = "idx_reservation_utilisateur", columnList = "utilisateur_id, cree_le")
        })
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Référence communiquée au conducteur dans la confirmation, ex. "RES-7F3K9Q2M". */
    @Column(nullable = false, unique = true, length = 20)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    /** Le conducteur qui a réservé : une réservation exige un compte. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicule_id", nullable = false)
    private Vehicule vehicule;

    /** Début du créneau : l'heure d'arrivée annoncée. */
    @Column(nullable = false)
    private LocalDateTime debut;

    /** Fin du créneau demandé. */
    @Column(nullable = false)
    private LocalDateTime fin;

    /** Heure après laquelle la réservation expire si le conducteur ne s'est pas présenté. */
    @Column(name = "limite_presentation", nullable = false)
    private LocalDateTime limitePresentation;

    @Column(name = "cree_le", nullable = false)
    private LocalDateTime creeLe;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReservation statut = StatutReservation.CONFIRMEE;

    /** Date de l'annulation, de l'expiration ou de la présentation du conducteur ; null tant qu'elle est confirmée. */
    @Column(name = "cloturee_le")
    private LocalDateTime clotureeLe;

    /** Le stationnement démarré sur la place réservée, quand le conducteur s'est présenté. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stationnement_id")
    private Stationnement stationnement;

    // Paiement du créneau au moment de réserver (retour des enseignants : une place bloquée pour rien coûte de
    // l'argent au parking). Remboursé intégralement si la réservation est annulée assez tôt, sinon conservé.
    @Column(name = "montant_paye", precision = 10, scale = 2)
    private BigDecimal montantPaye;

    @Enumerated(EnumType.STRING)
    @Column(name = "moyen_paiement", length = 20)
    private MoyenPaiement moyenPaiement;

    @Column(name = "reference_transaction", length = 40)
    private String referenceTransaction;

    @Column(name = "montant_rembourse", precision = 10, scale = 2)
    private BigDecimal montantRembourse;

    @Column(name = "rembourse_le")
    private LocalDateTime rembourseLe;

    protected Reservation() {
    }

    public Reservation(String reference, Place place, Utilisateur utilisateur, Vehicule vehicule,
                       LocalDateTime debut, LocalDateTime fin, LocalDateTime limitePresentation, LocalDateTime creeLe) {
        this.reference = reference;
        this.place = place;
        this.utilisateur = utilisateur;
        this.vehicule = vehicule;
        this.debut = debut;
        this.fin = fin;
        this.limitePresentation = limitePresentation;
        this.creeLe = creeLe;
    }

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public Place getPlace() { return place; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public Vehicule getVehicule() { return vehicule; }
    public LocalDateTime getDebut() { return debut; }
    public LocalDateTime getFin() { return fin; }
    public LocalDateTime getLimitePresentation() { return limitePresentation; }
    public LocalDateTime getCreeLe() { return creeLe; }
    public StatutReservation getStatut() { return statut; }
    public LocalDateTime getClotureeLe() { return clotureeLe; }
    public Stationnement getStationnement() { return stationnement; }
    public BigDecimal getMontantPaye() { return montantPaye; }
    public MoyenPaiement getMoyenPaiement() { return moyenPaiement; }
    public String getReferenceTransaction() { return referenceTransaction; }
    public BigDecimal getMontantRembourse() { return montantRembourse; }
    public LocalDateTime getRembourseLe() { return rembourseLe; }

    /** Le créneau a été payé à la réservation. */
    public void payer(BigDecimal montant, MoyenPaiement moyen, String referenceTransaction) {
        this.montantPaye = montant;
        this.moyenPaiement = moyen;
        this.referenceTransaction = referenceTransaction;
    }

    /** Remboursement intégral (annulation dans les temps). */
    public void rembourser(LocalDateTime maintenant) {
        this.montantRembourse = montantPaye;
        this.rembourseLe = maintenant;
    }

    /** Vrai tant que la place est tenue pour le conducteur : confirmée, et la limite de présentation n'est pas passée. */
    public boolean estActive(LocalDateTime maintenant) {
        // La limite de présentation est exclue : à l'heure limite exacte, la réservation est expirée.
        return statut == StatutReservation.CONFIRMEE && maintenant.isBefore(limitePresentation);
    }

    /**
     * Le statut à un instant donné : "expirée" dès que la limite de présentation est passée, même si le traitement
     * qui libère la place n'est pas encore passé.
     */
    public StatutReservation statutEffectif(LocalDateTime maintenant) {
        return statut == StatutReservation.CONFIRMEE && !estActive(maintenant) ? StatutReservation.EXPIREE : statut;
    }

    public void annuler(LocalDateTime maintenant) {
        this.statut = StatutReservation.ANNULEE;
        this.clotureeLe = maintenant;
    }

    public void expirer(LocalDateTime maintenant) {
        this.statut = StatutReservation.EXPIREE;
        this.clotureeLe = maintenant;
    }

    /** Le conducteur s'est présenté : son stationnement a démarré sur la place réservée. */
    public void honorer(Stationnement stationnement, LocalDateTime maintenant) {
        this.statut = StatutReservation.HONOREE;
        this.stationnement = stationnement;
        this.clotureeLe = maintenant;
    }
}
