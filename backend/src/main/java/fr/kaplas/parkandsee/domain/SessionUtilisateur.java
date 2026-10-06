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

import java.time.LocalDateTime;

/**
 * Session ouverte par une connexion (US16). Le jeton remis au navigateur n'est pas conservé :
 * seule son empreinte SHA-256 l'est, pour qu'une fuite de la base ne donne accès à aucun compte.
 */
@Entity
@Table(name = "session_utilisateur")
public class SessionUtilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "jeton_hash", nullable = false, unique = true, length = 64)
    private String jetonHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateur_id", nullable = false)
    private Utilisateur utilisateur;

    @Column(name = "cree_le", nullable = false)
    private LocalDateTime creeLe;

    @Column(name = "expire_le", nullable = false)
    private LocalDateTime expireLe;

    protected SessionUtilisateur() {
    }

    public SessionUtilisateur(String jetonHash, Utilisateur utilisateur, LocalDateTime creeLe, LocalDateTime expireLe) {
        this.jetonHash = jetonHash;
        this.utilisateur = utilisateur;
        this.creeLe = creeLe;
        this.expireLe = expireLe;
    }

    public Long getId() { return id; }
    public String getJetonHash() { return jetonHash; }
    public Utilisateur getUtilisateur() { return utilisateur; }
    public LocalDateTime getCreeLe() { return creeLe; }
    public LocalDateTime getExpireLe() { return expireLe; }
}
