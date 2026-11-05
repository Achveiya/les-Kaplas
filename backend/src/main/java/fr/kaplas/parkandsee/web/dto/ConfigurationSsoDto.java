package fr.kaplas.parkandsee.web.dto;

/**
 * US15 - Réponse de GET /api/auth/sso/config : l'écran de connexion n'affiche le bouton « Se connecter avec … » que si
 * le SSO est utilisable. Aucune donnée de configuration sensible (secret, adresses du fournisseur) n'en fait partie.
 */
public record ConfigurationSsoDto(boolean actif, String libelle) {
}
