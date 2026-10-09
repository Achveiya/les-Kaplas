package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.MoyenPaiement;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Corps de POST /api/paiements : soit {@code placeId} pour payer et démarrer un stationnement, soit
 * {@code stationnementId} pour payer la prolongation d'un stationnement en cours.
 * Le montant n'en fait pas partie : il est calculé par le serveur.
 * Le numéro de carte n'est pas validé par annotation, pour qu'il ne soit jamais recopié dans un message
 * d'erreur de validation ni dans les logs.
 */
public record PaiementRequete(
        Long placeId,
        Long stationnementId,
        @NotNull @Min(DUREE_MIN_MINUTES) @Max(DUREE_MAX_MINUTES) Integer dureeMinutes,
        @NotNull MoyenPaiement moyen,
        String numeroCarte) {

    public static final int DUREE_MIN_MINUTES = 15;
    public static final int DUREE_MAX_MINUTES = 24 * 60;

    /** Le numéro de carte est masqué : cette requête peut être journalisée sans risque. */
    @Override
    public String toString() {
        return "PaiementRequete[placeId=" + placeId + ", stationnementId=" + stationnementId
                + ", dureeMinutes=" + dureeMinutes + ", moyen=" + moyen
                + ", numeroCarte=" + (numeroCarte == null ? "absent" : "masqué") + "]";
    }
}
