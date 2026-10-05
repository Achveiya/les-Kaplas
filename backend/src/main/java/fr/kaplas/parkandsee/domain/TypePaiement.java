package fr.kaplas.parkandsee.domain;

public enum TypePaiement {
    /** Paiement qui démarre le stationnement (US2). */
    INITIAL,
    /** Paiement d'une prolongation d'un stationnement en cours (US4 / US17). */
    PROLONGATION
}
