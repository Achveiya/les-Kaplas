package fr.kaplas.parkandsee.service;

import org.springframework.http.HttpStatus;

/** Contrôle impossible (plaque mal saisie, véhicule inconnu) : un statut HTTP, un code stable et un message pour l'agent. */
public class ControleException extends RuntimeException {

    private final HttpStatus statut;
    private final String code;

    public ControleException(HttpStatus statut, String code, String message) {
        super(message);
        this.statut = statut;
        this.code = code;
    }

    public HttpStatus getStatut() { return statut; }
    public String getCode() { return code; }
}
