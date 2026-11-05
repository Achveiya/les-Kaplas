package fr.kaplas.parkandsee.web.dto;

/**
 * US13 - Verbalisation validée par l'agent. Seuls la plaque et le motif sont obligatoires.
 *
 * Le lieu est déduit du stationnement du véhicule quand il en a un ; sinon l'agent indique la place
 * ({@code placeId}) ou au moins la zone ({@code zoneId}). Le montant n'est jamais envoyé : le serveur le fixe
 * selon le motif.
 *
 * @param commentaire obligatoire pour le motif AUTRE ; 500 caractères au plus
 */
public record VerbalisationRequete(
        String plaque,
        String motif,
        Long zoneId,
        Long placeId,
        String commentaire) {
}
