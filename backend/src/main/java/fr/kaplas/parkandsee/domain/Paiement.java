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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Un stationnement peut avoir plusieurs paiements : paiement initial (US2) puis prolongations (US17). */
@Entity
@Table(name = "paiement")
public class Paiement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stationnement_id", nullable = false)
    private Stationnement stationnement;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal montant;

    @Column(name = "date_paiement", nullable = false)
    private LocalDateTime datePaiement;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MoyenPaiement moyen;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutPaiement statut = StatutPaiement.EN_ATTENTE;

    /** Identifiant renvoyé par le prestataire de paiement. */
    @Column(name = "reference_transaction", length = 100)
    private String referenceTransaction;

    /** Paiement initial ou prolongation ; null pour les paiements enregistrés avant l'ajout de ce champ. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private TypePaiement type;

    /** Période de stationnement payée par ce paiement : pour une prolongation, de l'ancienne à la nouvelle fin. */
    @Column(name = "periode_debut")
    private LocalDateTime periodeDebut;

    @Column(name = "periode_fin")
    private LocalDateTime periodeFin;

    /** Compte du conducteur connecté au moment de payer (US16) ; null pour un paiement sans compte. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "utilisateur_id")
    private Utilisateur utilisateur;

    protected Paiement() {
    }

    public Paiement(Stationnement stationnement, BigDecimal montant, MoyenPaiement moyen, LocalDateTime datePaiement) {
        this.stationnement = stationnement;
        this.montant = montant;
        this.moyen = moyen;
        this.datePaiement = datePaiement;
    }

    public Long getId() { return id; }
    public Stationnement getStationnement() { return stationnement; }
    public BigDecimal getMontant() { return montant; }
    public LocalDateTime getDatePaiement() { return datePaiement; }
    public MoyenPaiement getMoyen() { return moyen; }
    public StatutPaiement getStatut() { return statut; }
    public void setStatut(StatutPaiement statut) { this.statut = statut; }
    public String getReferenceTransaction() { return referenceTransaction; }
    public void setReferenceTransaction(String referenceTransaction) { this.referenceTransaction = referenceTransaction; }

    public Utilisateur getUtilisateur() { return utilisateur; }
    public void setUtilisateur(Utilisateur utilisateur) { this.utilisateur = utilisateur; }

    public TypePaiement getType() { return type; }
    public LocalDateTime getPeriodeDebut() { return periodeDebut; }
    public LocalDateTime getPeriodeFin() { return periodeFin; }

    /** Indique ce que le paiement a payé : le type et la période de stationnement. */
    public void setPeriode(TypePaiement type, LocalDateTime periodeDebut, LocalDateTime periodeFin) {
        this.type = type;
        this.periodeDebut = periodeDebut;
        this.periodeFin = periodeFin;
    }
}
