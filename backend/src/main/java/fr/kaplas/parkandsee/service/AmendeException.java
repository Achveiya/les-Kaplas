package fr.kaplas.parkandsee.service;

import org.springframework.http.HttpStatus;

/** Refus lié au paiement d'une amende par le conducteur : statut HTTP, code stable, message en français. */
public class AmendeException extends RuntimeException {

    private final HttpStatus statut;
    private final String code;

    public AmendeException(HttpStatus statut, String code, String message) {
        super(message);
        this.statut = statut;
        this.code = code;
    }

    public HttpStatus getStatut() { return statut; }
    public String getCode() { return code; }
}
