package fr.kaplas.parkandsee.web.dto;

import java.time.LocalDateTime;

/** SCRUM-73 - Une modification d'une règle d'accès : action (CREATION, DESACTIVATION), description, auteur, date. */
public record HistoriqueRegleDto(Long id, Long regleId, String action, String description, String auteur,
                                 LocalDateTime faitLe) {
}
