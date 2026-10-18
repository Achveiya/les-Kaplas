package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.StatutReservation;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * US5 - Une réservation telle qu'elle est renvoyée au conducteur : c'est aussi sa confirmation.
 *
 * {@code statut} : CONFIRMEE, HONOREE, ANNULEE ou EXPIREE (expirée dès que {@code limitePresentation} est passée).
 * {@code clotureeLe} : heure de l'annulation, de l'expiration ou de la présentation du conducteur ; null tant
 * qu'elle est confirmée. Pour une réservation expirée, c'est la limite de présentation.
 * {@code montantEstime} : tarif horaire x durée du créneau, à titre indicatif. La réservation elle-même est gratuite ;
 * le stationnement se paie à l'arrivée.
 */
public record ReservationDto(
        Long id,
        String reference,
        StatutReservation statut,
        LocalDateTime debut,
        LocalDateTime fin,
        LocalDateTime limitePresentation,
        LocalDateTime creeLe,
        Long placeId,
        String place,
        String zone,
        Integer niveau,
        Long parkingId,
        String parking,
        String adresse,
        BigDecimal tarifHoraire,
        BigDecimal montantEstime,
        String immatriculation,
        Long stationnementId,
        LocalDateTime clotureeLe) {
}
