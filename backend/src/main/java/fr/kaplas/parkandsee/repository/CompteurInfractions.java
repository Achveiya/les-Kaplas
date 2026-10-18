package fr.kaplas.parkandsee.repository;

import fr.kaplas.parkandsee.domain.MotifInfraction;

import java.time.LocalDateTime;

/** Projection (US14) : nombre d'infractions d'une zone pour un motif, et la plus récente. */
public interface CompteurInfractions {

    Long getZoneId();

    MotifInfraction getMotif();

    Long getTotal();

    LocalDateTime getDerniere();
}
