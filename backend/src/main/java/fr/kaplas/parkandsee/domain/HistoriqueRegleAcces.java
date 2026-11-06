package fr.kaplas.parkandsee.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * SCRUM-73 - Historique des modifications des règles d'accès d'une zone : qui, quand, quoi. Enregistré par le serveur
 * (pas par le navigateur) : partagé entre gestionnaires, non modifiable depuis l'écran, daté par le serveur.
 */
@Entity
@Table(name = "historique_regle_acces")
public class HistoriqueRegleAcces {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "zone_id", nullable = false)
    private Zone zone;

    @Column(name = "regle_id", nullable = false)
    private Long regleId;

    /** CREATION ou DESACTIVATION. */
    @Column(nullable = false, length = 20)
    private String action;

    @Column(nullable = false, length = 300)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id", nullable = false)
    private Utilisateur auteur;

    @Column(name = "fait_le", nullable = false)
    private LocalDateTime faitLe;

    protected HistoriqueRegleAcces() {
    }

    public HistoriqueRegleAcces(Zone zone, Long regleId, String action, String description, Utilisateur auteur,
                                LocalDateTime faitLe) {
        this.zone = zone;
        this.regleId = regleId;
        this.action = action;
        this.description = description;
        this.auteur = auteur;
        this.faitLe = faitLe;
    }

    public Long getId() { return id; }
    public Long getRegleId() { return regleId; }
    public String getAction() { return action; }
    public String getDescription() { return description; }
    public Utilisateur getAuteur() { return auteur; }
    public LocalDateTime getFaitLe() { return faitLe; }
}
