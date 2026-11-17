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
 * US13 / US14 - Infraction (verbalisation) relevée par un agent de contrôle, conservée pour l'historique.
 *
 * <ul>
 *   <li>{@code zone} est obligatoire et portée directement par l'infraction : l'historique par zone (US14) se lit
 *       sans jointure par la place, et une infraction reste rattachée à sa zone même sans place identifiée.</li>
 *   <li>{@code immatriculation} est la plaque telle qu'elle a été relevée : le procès-verbal ne change pas si le
 *       véhicule est modifié ensuite. {@code vehicule} est renseigné quand la plaque est connue de l'application.</li>
 *   <li>{@code place} et {@code stationnement} sont facultatifs : un véhicule sans stationnement n'a ni l'un ni l'autre
 *       en base.</li>
 * </ul>
 *
 * Index : (zone, date) pour l'historique d'une zone du plus récent au plus ancien, (date) pour l'historique de toutes
 * les zones, (plaque) pour retrouver les infractions d'un véhicule, (statut de transmission, dernière tentative)
 * pour que la relance (US13) retrouve vite les infractions pas encore transmises.
 *
 * Transmission (US13) : l'infraction est d'abord enregistrée ici, puis envoyée à l'API de verbalisation à distance.
 * Si l'API ne répond pas, elle reste EN_ATTENTE et la relance automatique la renvoie ; le numéro d'avis rendu par
 * l'API est gardé dans {@code referenceExterne}.
 */
@Entity
@Table(name = "infraction",
        indexes = {
                @Index(name = "idx_infraction_zone_date", columnList = "zone_id, date_infraction"),
                @Index(name = "idx_infraction_date", columnList = "date_infraction"),
                @Index(name = "idx_infraction_immatriculation", columnList = "immatriculation"),
                @Index(name = "idx_infraction_transmission", columnList = "statut_transmission, derniere_tentative")
        })
public class Infraction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Plaque relevée, au format AA-123-AA. */
    @Column(nullable = false, length = 15)
    private String immatriculation;

    /** Véhicule connu de l'application ; null si la plaque relevée n'y est pas enregistrée. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicule_id")
    private Vehicule vehicule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "zone_id", nullable = false)
    private Zone zone;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "place_id")
    private Place place;

    /** Stationnement contrôlé (expiré, par exemple) ; null si le véhicule n'en avait aucun. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stationnement_id")
    private Stationnement stationnement;

    /** Agent verbalisateur. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "agent_id", nullable = false)
    private Utilisateur agent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MotifInfraction motif;

    /** Horodatage du constat. */
    @Column(name = "date_infraction", nullable = false)
    private LocalDateTime dateInfraction;

    /** Montant de l'amende (forfait post-stationnement) ; null tant qu'il n'est pas fixé. */
    @Column(precision = 8, scale = 2)
    private BigDecimal montant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutInfraction statut = StatutInfraction.EMISE;

    @Column(length = 500)
    private String commentaire;

    /** US13 - Où en est l'envoi à l'API de verbalisation à distance. */
    @Enumerated(EnumType.STRING)
    @Column(name = "statut_transmission", nullable = false, length = 20)
    private StatutTransmission statutTransmission = StatutTransmission.EN_ATTENTE;

    /** Numéro d'avis de contravention rendu par l'API distante ; null tant que l'infraction n'est pas transmise. */
    @Column(name = "reference_externe", length = 40)
    private String referenceExterne;

    @Column(name = "tentatives_transmission", nullable = false)
    private int tentativesTransmission;

    @Column(name = "derniere_tentative")
    private LocalDateTime derniereTentative;

    /** Motif du rejet, ou dernière erreur technique de l'API distante. */
    @Column(name = "message_transmission", length = 255)
    private String messageTransmission;

    /** Une photo prise par l'agent est jointe comme preuve (table {@code photo_infraction}). */
    @Column(name = "avec_photo", nullable = false)
    private boolean avecPhoto;

    /** Paiement de l'amende par le conducteur (statut PAYEE) : date et référence du paiement (Stripe ou simulé). */
    @Column(name = "paye_le")
    private LocalDateTime payeLe;

    @Column(name = "reference_paiement", length = 60)
    private String referencePaiement;

    protected Infraction() {
    }

    public Infraction(String immatriculation, Vehicule vehicule, Zone zone, Place place, Stationnement stationnement,
                      Utilisateur agent, MotifInfraction motif, LocalDateTime dateInfraction) {
        this.immatriculation = immatriculation;
        this.vehicule = vehicule;
        this.zone = zone;
        this.place = place;
        this.stationnement = stationnement;
        this.agent = agent;
        this.motif = motif;
        this.dateInfraction = dateInfraction;
    }

    public Long getId() { return id; }
    public String getImmatriculation() { return immatriculation; }
    public Vehicule getVehicule() { return vehicule; }
    public Zone getZone() { return zone; }
    public Place getPlace() { return place; }
    public Stationnement getStationnement() { return stationnement; }
    public Utilisateur getAgent() { return agent; }
    public MotifInfraction getMotif() { return motif; }
    public LocalDateTime getDateInfraction() { return dateInfraction; }
    public BigDecimal getMontant() { return montant; }
    public void setMontant(BigDecimal montant) { this.montant = montant; }
    public StatutInfraction getStatut() { return statut; }
    public void setStatut(StatutInfraction statut) { this.statut = statut; }
    public String getCommentaire() { return commentaire; }
    public void setCommentaire(String commentaire) { this.commentaire = commentaire; }
    public StatutTransmission getStatutTransmission() { return statutTransmission; }
    public String getReferenceExterne() { return referenceExterne; }
    public int getTentativesTransmission() { return tentativesTransmission; }
    public LocalDateTime getDerniereTentative() { return derniereTentative; }
    public String getMessageTransmission() { return messageTransmission; }
    public boolean isAvecPhoto() { return avecPhoto; }
    public LocalDateTime getPayeLe() { return payeLe; }
    public String getReferencePaiement() { return referencePaiement; }

    /** Le conducteur a payé l'amende. */
    public void payer(String reference, LocalDateTime maintenant) {
        this.statut = StatutInfraction.PAYEE;
        this.referencePaiement = reference;
        this.payeLe = maintenant;
    }
    public void setAvecPhoto(boolean avecPhoto) { this.avecPhoto = avecPhoto; }

    /** Une tentative d'envoi à l'API distante commence. */
    public void nouvelleTentative(LocalDateTime maintenant) {
        this.tentativesTransmission++;
        this.derniereTentative = maintenant;
    }

    /** L'API distante a accepté l'infraction et lui a donné un numéro d'avis. */
    public void marquerTransmise(String numeroAvis) {
        this.statutTransmission = StatutTransmission.TRANSMISE;
        this.referenceExterne = numeroAvis;
        this.messageTransmission = null;
    }

    /** L'API distante a refusé l'infraction : elle ne sera pas renvoyée. */
    public void marquerRejetee(String motif) {
        this.statutTransmission = StatutTransmission.REJETEE;
        this.messageTransmission = tronquer(motif);
    }

    /** L'API distante n'a pas répondu : l'infraction sera renvoyée, sauf après la dernière tentative autorisée. */
    public void marquerEchecTemporaire(String erreur, boolean derniereTentativeAutorisee) {
        this.statutTransmission = derniereTentativeAutorisee ? StatutTransmission.ECHEC : StatutTransmission.EN_ATTENTE;
        this.messageTransmission = tronquer(erreur);
    }

    private static String tronquer(String message) {
        return message == null || message.length() <= 255 ? message : message.substring(0, 255);
    }
}
