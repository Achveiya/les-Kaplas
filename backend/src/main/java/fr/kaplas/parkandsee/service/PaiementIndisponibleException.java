package fr.kaplas.parkandsee.service;

/** Le paiement n'a pas pu être traité (erreur technique) : rien n'a été débité, le conducteur peut réessayer. */
public class PaiementIndisponibleException extends RuntimeException {

    public PaiementIndisponibleException(String message) {
        super(message);
    }
}
