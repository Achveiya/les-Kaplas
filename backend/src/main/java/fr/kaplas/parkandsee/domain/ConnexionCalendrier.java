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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * SCRUM-77 - Connexion d'un compte à son calendrier professionnel (au plus une par compte).
 *
 * Le calendrier s'abonne à une adresse secrète qui contient un jeton. Comme pour les sessions (US16), seul le
 * hachage SHA-256 du jeton est conservé : une fuite de la base ne permet pas de lire les calendriers. Le jeton n'est
 * montré qu'une fois, à la connexion ; reconnecter le calendrier en crée un nouveau et l'ancien lien cesse de marcher.
 */
@Entity
@Table(name = "connexion_calendrier")
public class ConnexionCalendrier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false, unique = true)
    private Utilisateur utilisateur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FournisseurCalendrier fournisseur;

    @Column(name = "jeton_hash", nullable = false, unique = true, length = 64)
    private String jetonHash;

    @Column(name = "connecte_le", nullable = false)
    private LocalDateTime connecteLe;

    /** Dernière lecture du flux par le calendrier : montre à l'utilisateur que la synchronisation marche. */
    @Column(name = "derniere_synchro_le")
    private LocalDateTime derniereSynchroLe;

    protected ConnexionCalendrier() {
    }

    public ConnexionCalendrier(Utilisateur utilisateur, FournisseurCalendrier fournisseur, String jetonHash,
                               LocalDateTime connecteLe) {
        this.utilisateur = utilisateur;
        this.fournisseur = fournisseur;
        this.jetonHash = jetonHash;
        this.connecteLe = connecteLe;
    }

    /** Nouveau jeton (reconnexion) : l'ancien lien ne donne plus rien. */
    public void renouveler(FournisseurCalendrier fournisseur, String jetonHash, LocalDateTime maintenant) {
        this.fournisseur = fournisseur;
        this.jetonHash = jetonHash;
        this.connecteLe = maintenant;
        this.derniereSynchroLe = null;
    }

    public void synchronise(LocalDateTime maintenant) {
        this.derniereSynchroLe = maintenant;
    }

    public Long getId() { return id; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public FournisseurCalendrier getFournisseur() { return fournisseur; }
    public String getJetonHash() { return jetonHash; }
    public LocalDateTime getConnecteLe() { return connecteLe; }
    public LocalDateTime getDerniereSynchroLe() { return derniereSynchroLe; }
}
