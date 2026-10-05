package fr.kaplas.parkandsee.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Corps de PATCH /api/stationnements/{id}/prolonger : durée à ajouter, en minutes. */
public record ProlongationRequete(
        @NotNull @Min(1) @Max(MINUTES_MAX) Integer minutes) {

    /** Durée maximale ajoutée en une seule prolongation. */
    public static final int MINUTES_MAX = 240;
}
