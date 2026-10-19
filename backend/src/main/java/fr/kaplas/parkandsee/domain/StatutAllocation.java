package fr.kaplas.parkandsee.domain;

/** SCRUM-26 - Où en est l'allocation d'une place à un employé, à un instant donné. */
public enum StatutAllocation {
    /** La période d'allocation n'a pas encore commencé. */
    A_VENIR,
    /** La place est allouée à l'employé en ce moment. */
    EN_COURS,
    /** La date de fin est passée. */
    TERMINEE,
    /** Retirée par le gestionnaire avant la date de fin. */
    REVOQUEE
}
