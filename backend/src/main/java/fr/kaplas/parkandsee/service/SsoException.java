package fr.kaplas.parkandsee.service;

/**
 * US15 - Échec d'une connexion SSO : un code stable (renvoyé au navigateur dans {@code /connexion?sso=echec&raison=})
 * et un message pour le journal. Le message n'est jamais affiché tel quel : l'écran de connexion choisit le sien selon
 * le code, et propose la connexion classique.
 */
public class SsoException extends RuntimeException {

    private final String code;

    public SsoException(String code, String message) {
        super(message);
        this.code = code;
    }

    public SsoException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String getCode() { return code; }
}
