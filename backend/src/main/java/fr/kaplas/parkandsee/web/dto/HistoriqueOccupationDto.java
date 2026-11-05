package fr.kaplas.parkandsee.web.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * US12 - Évolution de l'occupation d'un parking (ou de tous, {@code parkingId} null) sur la période [du, au], jours
 * inclus. Les relevés sont regroupés par intervalles de {@code pasMinutes} : chaque point en donne la moyenne.
 *
 * Taux d'occupation : places occupées ou réservées, rapportées aux places en service (hors service exclues), en %.
 * {@code tauxMoyen} et {@code pic} sont null s'il n'y a aucun relevé sur la période.
 */
public record HistoriqueOccupationDto(
        Long parkingId,
        String parking,
        LocalDate du,
        LocalDate au,
        int pasMinutes,
        long nombreReleves,
        Double tauxMoyen,
        Pic pic,
        List<Point> points) {

    /** Le relevé le plus chargé de la période. */
    public record Pic(LocalDateTime date, double taux) {
    }

    /**
     * Un intervalle [debut, debut + pasMinutes[ : taux moyen et taux le plus haut relevé, puis le nombre moyen de
     * places dans chaque statut (à une décimale).
     */
    public record Point(
            LocalDateTime debut,
            double taux,
            double tauxMax,
            double places,
            double libres,
            double occupees,
            double reservees,
            double horsService) {
    }
}
