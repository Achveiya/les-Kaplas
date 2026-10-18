package fr.kaplas.parkandsee.web.dto;

import java.util.List;

/** US14 - Une page de l'historique : les infractions, le numéro de page (à partir de 0) et le nombre total. */
public record PageInfractionsDto(
        List<InfractionDto> infractions,
        int page,
        int taille,
        long total,
        int totalPages) {
}
