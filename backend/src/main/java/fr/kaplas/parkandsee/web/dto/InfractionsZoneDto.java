package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.MotifInfraction;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * US14 - Infractions d'une zone sur la période demandée : le total, le détail par motif (seuls les motifs présents)
 * et la date de la plus récente (null si la zone n'en a aucune).
 */
public record InfractionsZoneDto(
        Long zoneId,
        String zone,
        String zoneNom,
        Integer niveau,
        Long parkingId,
        String parking,
        long total,
        Map<MotifInfraction, Long> parMotif,
        LocalDateTime derniereInfraction) {
}
