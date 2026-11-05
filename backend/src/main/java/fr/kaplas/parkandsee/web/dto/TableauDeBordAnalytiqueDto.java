package fr.kaplas.parkandsee.web.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Jira US13 - Tableau de bord analytique du gestionnaire, sur une période (GET /api/statistiques/tableau-de-bord).
 *
 * Les taux sont des pourcentages arrondis à 0,1, ou null quand ils ne se calculent pas (aucun relevé d'occupation,
 * aucun stationnement pour le taux d'infractions). Un taux d'occupation se calcule sur les relevés historisés (US12) :
 * places occupées ou réservées, rapportées aux places en service.
 *
 * @param periode            jours demandés et intervalle réellement analysé (il s'arrête à l'heure actuelle)
 * @param parking            le parking analysé, ou null pour tous les parkings
 * @param indicateurs        les indicateurs clés de la période
 * @param parJour            une entrée par jour de la période (déjà commencé), dans l'ordre
 * @param profilHoraire      24 entrées, de 0 h à 23 h : occupation moyenne de chaque heure de la journée
 * @param profilHebdomadaire 7 entrées, du lundi (1) au dimanche (7) : occupation moyenne de chaque jour de la semaine
 * @param parZone            les zones du périmètre, de la plus occupée à la moins occupée
 * @param parMotif           les infractions de la période par motif, du plus fréquent au moins fréquent
 * @param genereLe           heure du calcul
 */
public record TableauDeBordAnalytiqueDto(
        Periode periode,
        ParkingAnalyse parking,
        Indicateurs indicateurs,
        List<Jour> parJour,
        List<Heure> profilHoraire,
        List<JourSemaine> profilHebdomadaire,
        List<Zone> parZone,
        List<Motif> parMotif,
        LocalDateTime genereLe) {

    /** {@code du} et {@code au} inclus ; {@code debut} et {@code fin} : l'intervalle analysé [debut, fin[. */
    public record Periode(LocalDate du, LocalDate au, int jours, LocalDateTime debut, LocalDateTime fin) {
    }

    public record ParkingAnalyse(Long id, String nom) {
    }

    /**
     * @param places                    places en service aujourd'hui dans le périmètre (hors service exclues)
     * @param tauxOccupationMoyen       occupation moyenne sur toute la période
     * @param pic                       le relevé le plus chargé de la période, ou null sans aucune occupation
     * @param heureDePointe             l'heure de la journée (0 à 23) la plus chargée en moyenne, ou null
     * @param tauxOccupationHeureDePointe occupation moyenne de cette heure
     * @param stationnements            stationnements commencés pendant la période
     * @param dureeMoyenneMinutes       durée moyenne de ces stationnements, ou null s'il n'y en a aucun
     * @param infractions               infractions relevées pendant la période (hors annulées)
     * @param tauxInfractions           infractions pour 100 stationnements, ou null sans stationnement
     */
    public record Indicateurs(
            int places,
            Double tauxOccupationMoyen,
            Pic pic,
            Integer heureDePointe,
            Double tauxOccupationHeureDePointe,
            long stationnements,
            Long dureeMoyenneMinutes,
            long infractions,
            Double tauxInfractions) {
    }

    /** Pic d'affluence : le relevé (quart d'heure [debut, fin[) le plus chargé, et ses places prises. */
    public record Pic(LocalDateTime debut, LocalDateTime fin, double tauxOccupation, double placesOccupees) {
    }

    public record Jour(LocalDate date, Double tauxOccupation, long stationnements, long infractions) {
    }

    public record Heure(int heure, Double tauxOccupation) {
    }

    public record JourSemaine(int jour, String libelle, Double tauxOccupation) {
    }

    public record Zone(Long zoneId, String code, String nom, Long parkingId, String parking, int places,
                       Double tauxOccupation, long infractions) {
    }

    public record Motif(String motif, long nombre) {
    }
}
