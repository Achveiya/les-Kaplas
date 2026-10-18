package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.MotifInfraction;

import java.math.BigDecimal;

/** US13 - Montant de l'amende pour un motif, affiché à l'agent avant qu'il valide la verbalisation. */
public record BaremeDto(MotifInfraction motif, BigDecimal montant) {
}
