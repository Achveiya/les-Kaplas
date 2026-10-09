package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;

import java.math.BigDecimal;

/** Une place avec sa zone et son parking : ce qu'il faut pour le récapitulatif avant paiement (US2). */
public record PlaceDetailDto(
        Long id,
        String numero,
        TypePlace type,
        StatutPlace statut,
        String zone,
        Integer niveau,
        Long parkingId,
        String parking,
        String adresse,
        BigDecimal tarifHoraire) {
}
