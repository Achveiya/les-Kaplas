package fr.kaplas.parkandsee.service;

import org.springframework.http.HttpStatus;

/** SCRUM-34 - Refus lié au calendrier professionnel : statut HTTP, code stable et message en français. */
public class CalendrierException extends RuntimeException {

    private final HttpStatus statut;
    private final String code;

    public CalendrierException(HttpStatus statut, String code, String message) {
        super(message);
        this.statut = statut;
        this.code = code;
    }

    public HttpStatus getStatut() { return statut; }
    public String getCode() { return code; }
}
