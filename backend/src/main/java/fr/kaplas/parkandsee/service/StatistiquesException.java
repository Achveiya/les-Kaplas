package fr.kaplas.parkandsee.service;

import org.springframework.http.HttpStatus;

/** Jira US13 - Tableau de bord analytique impossible à calculer : un statut HTTP, un code stable et un message. */
public class StatistiquesException extends RuntimeException {

    private final HttpStatus statut;
    private final String code;

    public StatistiquesException(HttpStatus statut, String code, String message) {
        super(message);
        this.statut = statut;
        this.code = code;
    }

    public HttpStatus getStatut() { return statut; }
    public String getCode() { return code; }
}
