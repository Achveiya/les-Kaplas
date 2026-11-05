package fr.kaplas.parkandsee.service;

import org.springframework.http.HttpStatus;

/** Réservation impossible : un statut HTTP, un code stable et un message pour le conducteur. */
public class ReservationException extends RuntimeException {

    private final HttpStatus statut;
    private final String code;

    public ReservationException(HttpStatus statut, String code, String message) {
        super(message);
        this.statut = statut;
        this.code = code;
    }

    public HttpStatus getStatut() { return statut; }
    public String getCode() { return code; }
}
