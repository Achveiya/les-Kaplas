package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.StatutStationnement;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Un stationnement tel que le suit le conducteur : où, jusqu'à quand, à quel tarif. */
public record StationnementDto(
        Long id,
        StatutStationnement statut,
        LocalDateTime debut,
        LocalDateTime finPrevue,
        String place,
        String zone,
        Integer niveau,
        Long parkingId,
        String parking,
        String adresse,
        BigDecimal tarifHoraire,
        String immatriculation) {
}
