package fr.kaplas.parkandsee.repository;

import java.time.LocalDateTime;

/** Projection (US12) : l'occupation d'un parking, ou de tous, lors d'un passage de l'historisation. */
public interface OccupationReleve {

    LocalDateTime getDateReleve();

    Long getPlaces();

    Long getLibres();

    Long getOccupees();

    Long getReservees();

    Long getHorsService();
}
