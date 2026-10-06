package fr.kaplas.parkandsee.web.dto;

/** Corps de POST /api/auth/connexion. */
public record ConnexionRequete(String email, String motDePasse) {

    /** Le mot de passe est masqué : cette requête peut être journalisée sans risque. */
    @Override
    public String toString() {
        return "ConnexionRequete[email=" + email + ", motDePasse=masqué]";
    }
}
