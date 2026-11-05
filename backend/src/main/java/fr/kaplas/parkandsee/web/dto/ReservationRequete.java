package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.MoyenPaiement;

/**
 * Corps de POST /api/reservations : la place à réserver, le créneau demandé et le paiement du créneau.
 *
 * @param debut        heure d'arrivée, au format AAAA-MM-JJTHH:MM (heure locale), ex. "2026-10-13T18:30"
 * @param dureeMinutes durée du créneau, de 30 minutes à 24 heures
 * @param moyen        moyen de paiement (paiement simulé) ; le créneau se paie à la réservation
 * @param numeroCarte  numéro de carte de test pour CB ; jamais journalisé
 */
public record ReservationRequete(Long placeId, String debut, Integer dureeMinutes, MoyenPaiement moyen,
                                 String numeroCarte) {

    /** Le numéro de carte est masqué : cette requête peut être journalisée sans risque. */
    @Override
    public String toString() {
        return "ReservationRequete[placeId=" + placeId + ", debut=" + debut + ", dureeMinutes=" + dureeMinutes
                + ", moyen=" + moyen + ", numeroCarte=" + (numeroCarte == null ? "absent" : "masqué") + "]";
    }
}
