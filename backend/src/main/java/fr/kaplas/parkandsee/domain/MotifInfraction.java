package fr.kaplas.parkandsee.domain;

/**
 * US13 / US14 - Motif d'une infraction relevée par un agent. Les deux premiers reprennent les motifs du contrôle
 * par la plaque (US10, ControleDto), pour qu'une verbalisation faite depuis le contrôle garde le même motif.
 */
public enum MotifInfraction {
    /** Le stationnement payé a dépassé sa fin prévue. */
    STATIONNEMENT_EXPIRE,
    /** Aucun stationnement payé (ni réservation) en cours pour le véhicule. */
    AUCUN_STATIONNEMENT,
    /** Stationnement gênant : hors emplacement, sur une allée de circulation, devant une issue... */
    STATIONNEMENT_GENANT,
    /** Place réservée (PMR, recharge électrique, moto) occupée par un véhicule qui n'y a pas droit. */
    PLACE_NON_AUTORISEE,
    /** Autre motif, précisé dans le commentaire de l'agent. */
    AUTRE
}
