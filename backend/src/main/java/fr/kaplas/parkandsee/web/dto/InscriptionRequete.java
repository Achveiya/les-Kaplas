package fr.kaplas.parkandsee.web.dto;

/**
 * Corps de POST /api/auth/inscription. Les champs sont contrôlés par AuthService, sans annotation de
 * validation, pour que le mot de passe ne soit jamais recopié dans un message d'erreur ni dans les logs.
 */
public record InscriptionRequete(String prenom, String nom, String email, String motDePasse) {

    /** Le mot de passe est masqué : cette requête peut être journalisée sans risque. */
    @Override
    public String toString() {
        return "InscriptionRequete[prenom=" + prenom + ", nom=" + nom + ", email=" + email + ", motDePasse=masqué]";
    }
}
