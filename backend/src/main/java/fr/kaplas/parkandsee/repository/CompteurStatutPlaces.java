package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.StatutPlace;

/** Projection (tableau de bord de l'agent) : nombre de places d'une zone dans un statut. */
public interface CompteurStatutPlaces {

    Long getZoneId();

    StatutPlace getStatut();

    Long getTotal();
}
