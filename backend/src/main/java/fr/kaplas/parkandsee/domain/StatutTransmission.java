package fr.kaplas.parkandsee.domain;

/** US13 - Envoi d'une infraction à l'API de verbalisation à distance. */
public enum StatutTransmission {
    /** Enregistrée localement, pas encore acceptée par l'API distante (premier envoi en cours ou relance prévue). */
    EN_ATTENTE,
    /** Acceptée par l'API distante, qui a rendu un numéro d'avis. */
    TRANSMISE,
    /** Refusée par l'API distante (données invalides) : elle n'est pas renvoyée. */
    REJETEE,
    /** L'API distante n'a pas répondu après le nombre maximal de tentatives : à reprendre à la main. */
    ECHEC
}
