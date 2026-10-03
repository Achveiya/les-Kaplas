package fr.kaplas.parkandsee.domain;

public enum StatutStationnement {
    EN_COURS,
    /**
     * Fin prévue dépassée sans prolongation (US4). Statut déduit à la lecture par l'API :
     * il n'est pas écrit en base tant qu'aucun traitement planifié ne clôture les stationnements.
     */
    EXPIRE,
    TERMINE
}
