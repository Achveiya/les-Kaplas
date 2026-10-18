package fr.kaplas.parkandsee.service;

/** L'API de verbalisation à distance n'a pas répondu (coupure, délai, erreur serveur) : l'envoi sera retenté. */
public class ApiVerbalisationIndisponibleException extends RuntimeException {

    public ApiVerbalisationIndisponibleException(String message) {
        super(message);
    }
}
