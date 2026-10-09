package fr.kaplas.parkandsee.service;

import org.springframework.http.HttpStatus;

/** Erreur d'authentification ou de compte : un statut HTTP, un code stable et un message pour l'utilisateur. */
public class AuthException extends RuntimeException {

    private final HttpStatus statut;
    private final String code;

    public AuthException(HttpStatus statut, String code, String message) {
        super(message);
        this.statut = statut;
        this.code = code;
    }

    public HttpStatus getStatut() { return statut; }
    public String getCode() { return code; }
}
