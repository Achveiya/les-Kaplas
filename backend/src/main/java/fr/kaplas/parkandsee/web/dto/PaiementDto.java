package fr.kaplas.parkandsee.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import fr.kaplas.parkandsee.domain.MoyenPaiement;
import fr.kaplas.parkandsee.domain.StatutPaiement;
import fr.kaplas.parkandsee.domain.TypePaiement;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Un paiement et le stationnement qu'il a payé : sert de réponse au paiement et de reçu. Sans numéro de carte.
 * {@code periodeDebut} / {@code periodeFin} : la période payée (pour une prolongation, de l'ancienne à la nouvelle
 * fin) ; {@code finPrevue} : la fin actuelle du stationnement.
 * {@code payeur} : le conducteur connecté qui a payé, sous la forme "Camille M." ; le champ est absent
 * de la réponse pour un paiement sans compte.
 */
public record PaiementDto(
        Long id,
        TypePaiement type,
        StatutPaiement statut,
        BigDecimal montant,
        MoyenPaiement moyen,
        LocalDateTime datePaiement,
        String referenceTransaction,
        Long stationnementId,
        LocalDateTime periodeDebut,
        LocalDateTime periodeFin,
        LocalDateTime finPrevue,
        String place,
        String zone,
        Integer niveau,
        Long parkingId,
        String parking,
        String adresse,
        BigDecimal tarifHoraire,
        String immatriculation,
        @JsonInclude(JsonInclude.Include.NON_NULL) String payeur) {
}
