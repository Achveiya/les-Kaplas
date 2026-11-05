package fr.kaplas.parkandsee.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "utilisateur")
public class Utilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 100)
    private String prenom;

    @Column(nullable = false, unique = true)
    private String email;

    /** Hash du mot de passe (US16) : jamais le mot de passe en clair. */
    @Column(name = "mot_de_passe_hash", nullable = false)
    private String motDePasseHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    /** Badge d'accès (US10), facultatif. */
    @Column(name = "numero_badge", unique = true, length = 50)
    private String numeroBadge;

    /**
     * US15 - Identifiant du compte chez le fournisseur d'identité de l'organisation (claim {@code sub} de l'ID token
     * OpenID Connect), null pour un compte qui ne s'est jamais connecté par SSO. Il relie le compte professionnel à ce
     * compte, même si l'e-mail change ensuite.
     */
    @Column(name = "sso_sujet", unique = true)
    private String ssoSujet;

    @Column(name = "date_creation", nullable = false)
    private LocalDateTime dateCreation = LocalDateTime.now();

    protected Utilisateur() {
    }

    public Utilisateur(String nom, String prenom, String email, String motDePasseHash, Role role) {
        this.nom = nom;
        this.prenom = prenom;
        this.email = email;
        this.motDePasseHash = motDePasseHash;
        this.role = role;
    }

    public Long getId() { return id; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getPrenom() { return prenom; }
    public void setPrenom(String prenom) { this.prenom = prenom; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getMotDePasseHash() { return motDePasseHash; }
    public void setMotDePasseHash(String motDePasseHash) { this.motDePasseHash = motDePasseHash; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public String getNumeroBadge() { return numeroBadge; }
    public void setNumeroBadge(String numeroBadge) { this.numeroBadge = numeroBadge; }
    public String getSsoSujet() { return ssoSujet; }
    public void setSsoSujet(String ssoSujet) { this.ssoSujet = ssoSujet; }
    public LocalDateTime getDateCreation() { return dateCreation; }
}
