package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.MoyenPaiement;
import fr.kaplas.parkandsee.domain.StatutPaiement;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Un paiement et le stationnement qu'il a payé : sert de réponse au paiement et de reçu. Sans numéro de carte. */
public record PaiementDto(
        Long id,
        StatutPaiement statut,
        BigDecimal montant,
        MoyenPaiement moyen,
        LocalDateTime datePaiement,
        String referenceTransaction,
        Long stationnementId,
        LocalDateTime debut,
        LocalDateTime finPrevue,
        String place,
        String zone,
        Integer niveau,
        Long parkingId,
        String parking,
        String adresse,
        BigDecimal tarifHoraire,
        String immatriculation) {
}
