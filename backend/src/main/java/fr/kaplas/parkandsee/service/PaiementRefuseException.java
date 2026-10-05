package fr.kaplas.parkandsee.service;

/** Le moyen de paiement a été refusé : le motif est destiné au conducteur. */
public class PaiementRefuseException extends RuntimeException {

    public PaiementRefuseException(String motif) {
        super(motif);
    }
}
