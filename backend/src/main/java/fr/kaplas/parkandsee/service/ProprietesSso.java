package fr.kaplas.parkandsee.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * US15 - Configuration du SSO OpenID Connect (propriétés {@code parkandsee.sso.*}, alimentées par les variables
 * d'environnement {@code SSO_*} : voir application.properties et docs/sso-us15.md). Le SSO est coupé par défaut : sans
 * configuration, seule la connexion par e-mail et mot de passe est proposée.
 *
 * @param active             active le SSO ({@code SSO_ACTIVE})
 * @param libelle            nom du fournisseur affiché sur le bouton ({@code SSO_LIBELLE})
 * @param issuer             émetteur OpenID Connect ({@code SSO_ISSUER_URI}) : sa configuration est lue à
 *                           {@code <issuer>/.well-known/openid-configuration}
 * @param clientId           identifiant de l'application chez le fournisseur ({@code SSO_CLIENT_ID})
 * @param clientSecret       secret de l'application ({@code SSO_CLIENT_SECRET}) ; jamais renvoyé ni journalisé
 * @param redirectUri        adresse de retour déclarée chez le fournisseur : la route {@code /api/auth/sso/retour}
 *                           ({@code SSO_REDIRECT_URI})
 * @param urlFrontend        adresse de l'application web, où le navigateur revient après le SSO ({@code SSO_URL_FRONTEND})
 * @param scopes             scopes demandés ({@code SSO_SCOPES}) ; {@code openid} est toujours demandé
 * @param claimRoles         claim de l'ID token qui porte les rôles ou groupes, ex. "roles" ou "groups" ({@code SSO_CLAIM_ROLES})
 * @param valeurGestionnaire valeur de ce claim qui donne le rôle gestionnaire ({@code SSO_VALEUR_GESTIONNAIRE})
 * @param valeurAgent        valeur de ce claim qui donne le rôle agent ({@code SSO_VALEUR_AGENT})
 * @param emailVerifieRequis n'accepte que les e-mails vérifiés par le fournisseur (claim {@code email_verified}),
 *                           pour qu'un compte existant ne soit pas relié sur la foi d'un e-mail non vérifié
 *                           ({@code SSO_EMAIL_VERIFIE_REQUIS})
 * @param delaiReseau        délai maximal d'un appel au fournisseur : en cas de panne, l'échec est rapide et la
 *                           connexion classique reste utilisable
 */
@ConfigurationProperties(prefix = "parkandsee.sso")
public record ProprietesSso(
        @DefaultValue("false") boolean active,
        @DefaultValue("Compte professionnel") String libelle,
        String issuer,
        String clientId,
        String clientSecret,
        String redirectUri,
        @DefaultValue("http://localhost:3000") String urlFrontend,
        @DefaultValue("openid profile email") String scopes,
        String claimRoles,
        String valeurGestionnaire,
        String valeurAgent,
        @DefaultValue("true") boolean emailVerifieRequis,
        @DefaultValue("5s") Duration delaiReseau) {

    /** Le SSO est proposé s'il est activé et que l'émetteur, l'application et l'adresse de retour sont configurés. */
    public boolean estUtilisable() {
        return active && renseigne(issuer) && renseigne(clientId) && renseigne(redirectUri);
    }

    /** L'émetteur sans barre finale : c'est la valeur attendue dans le claim {@code iss}. */
    public String emetteur() {
        return issuer == null ? null : issuer.replaceAll("/+$", "");
    }

    /** L'adresse de l'application web sans barre finale. */
    public String frontend() {
        return urlFrontend.replaceAll("/+$", "");
    }

    private static boolean renseigne(String valeur) {
        return valeur != null && !valeur.isBlank();
    }
}
