package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.TypeVehicule;

import java.time.LocalDateTime;

/**
 * US10 - Résultat du contrôle d'une plaque : le véhicule, s'il est en règle ou en infraction, et le stationnement
 * sur lequel ce résultat s'appuie.
 *
 * {@code statut} : EN_REGLE ou EN_INFRACTION. {@code motif} et {@code messageMotif} ne sont renseignés que pour une
 * infraction (STATIONNEMENT_EXPIRE, AUCUN_STATIONNEMENT). {@code verbalisationPossible} : l'agent peut verbaliser ;
 * aucune verbalisation n'est créée par le contrôle lui-même.
 * Les champs du stationnement (parking, zone, niveau, place, début, fin) sont null si le véhicule n'en a aucun.
 */
public record ControleDto(
        String immatriculation,
        TypeVehicule typeVehicule,
        String statut,
        String motif,
        String messageMotif,
        boolean verbalisationPossible,
        String parking,
        String zone,
        Integer niveau,
        String place,
        LocalDateTime debut,
        LocalDateTime finPrevue,
        LocalDateTime controleLe) {

    public static final String EN_REGLE = "EN_REGLE";
    public static final String EN_INFRACTION = "EN_INFRACTION";
    public static final String MOTIF_STATIONNEMENT_EXPIRE = "STATIONNEMENT_EXPIRE";
    public static final String MOTIF_AUCUN_STATIONNEMENT = "AUCUN_STATIONNEMENT";
}
