package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutTransmission;
import fr.kaplas.parkandsee.domain.TypeVehicule;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * US13 / US14 - Une infraction : ligne de l'historique et réponse de la verbalisation. {@code agent} est le prénom et
 * l'initiale du nom de l'agent verbalisateur ("Sami D."). {@code typeVehicule} et {@code place} sont null quand ils
 * ne sont pas connus. {@code statutTransmission}, {@code referenceExterne} (numéro d'avis) et
 * {@code messageTransmission} disent où en est l'envoi à l'API de verbalisation à distance. {@code photo} : une photo
 * de preuve est jointe (GET /api/infractions/{id}/photo).
 */
public record InfractionDto(
        Long id,
        String immatriculation,
        TypeVehicule typeVehicule,
        MotifInfraction motif,
        StatutInfraction statut,
        LocalDateTime dateInfraction,
        BigDecimal montant,
        Long parkingId,
        String parking,
        Long zoneId,
        String zone,
        String zoneNom,
        Integer niveau,
        String place,
        String agent,
        String commentaire,
        StatutTransmission statutTransmission,
        String referenceExterne,
        String messageTransmission,
        int tentativesTransmission,
        boolean photo,
        LocalDateTime payeLe) {
}
