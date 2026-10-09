package fr.kaplas.parkandsee.web.dto;

/** Corps de PATCH /api/auth/moi/mot-de-passe : l'ancien mot de passe est exigé pour en choisir un nouveau. */
public record MotDePasseRequete(String ancienMotDePasse, String nouveauMotDePasse) {

    /** Les mots de passe sont masqués : cette requête peut être journalisée sans risque. */
    @Override
    public String toString() {
        return "MotDePasseRequete[ancienMotDePasse=masqué, nouveauMotDePasse=masqué]";
    }
}
