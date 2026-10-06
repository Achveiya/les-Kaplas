package fr.kaplas.parkandsee.domain;

/**
 * État temps réel d'une place : c'est la source de vérité lue par l'API de disponibilité (US1).
 * Il est mis à jour à l'entrée/sortie d'un véhicule (capteur, début/fin de stationnement).
 */
public enum StatutPlace {
    LIBRE,
    OCCUPEE,
    RESERVEE,
    HORS_SERVICE
}
