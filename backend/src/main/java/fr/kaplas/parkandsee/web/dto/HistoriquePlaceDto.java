package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.TypePlace;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * US12 - Historique d'une place sur la période [du, au], jours inclus, arrêtée à l'heure actuelle : les périodes
 * successives pendant lesquelles la place a gardé le même statut.
 *
 * Taux d'occupation : temps occupé ou réservé, rapporté au temps en service (hors service et statut inconnu exclus),
 * en %. Null si la place n'a jamais été en service sur la période. {@code occupations} compte les périodes "occupée"
 * (un stationnement) ; leur durée moyenne est tronquée aux bornes de la période.
 */
public record HistoriquePlaceDto(
        Long placeId,
        String numero,
        TypePlace type,
        String zone,
        Integer niveau,
        Long parkingId,
        String parking,
        StatutPlace statutActuel,
        LocalDate du,
        LocalDate au,
        Double tauxOccupation,
        int occupations,
        Long dureeMoyenneOccupationMinutes,
        List<Periode> periodes) {

    /**
     * La place a gardé {@code statut} sur [debut, fin[. Statut null : inconnu, avant le premier changement enregistré.
     */
    public record Periode(LocalDateTime debut, LocalDateTime fin, StatutPlace statut, long minutes) {
    }
}
