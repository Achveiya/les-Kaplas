package fr.kaplas.parkandsee.domain;

/** US5 - Suite donnée à une réservation. */
public enum StatutReservation {
    /** La place est réservée : le conducteur est attendu jusqu'à la limite de présentation. */
    CONFIRMEE,
    /** Le conducteur s'est présenté : il a payé et démarré son stationnement sur la place réservée. */
    HONOREE,
    /** Annulée par le conducteur avant son expiration : la place est redevenue libre. */
    ANNULEE,
    /** Le conducteur ne s'est pas présenté avant la limite de présentation. */
    EXPIREE
}
