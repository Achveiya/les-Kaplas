// US12 - Suivi de l'occupation des places dans le temps, par un gestionnaire.
// Les appels portent le jeton de la session du gestionnaire.
import { appeler } from "./infractions";

/** Seuls les gestionnaires suivent l'occupation dans le temps (comme côté serveur, GestionnaireController). */
export function estGestionnaire(utilisateur) {
  return utilisateur?.role === "GESTIONNAIRE";
}

/**
 * GET /api/gestionnaire/occupation : l'évolution de l'occupation d'un parking (de tous sans parkingId).
 * Filtres facultatifs : { parkingId, du, au } (du / au : "AAAA-MM-JJ", inclus ; 7 derniers jours par défaut).
 * Renvoie { parkingId, parking, du, au, pasMinutes, nombreReleves, tauxMoyen, pic: { date, taux },
 *   points: [{ debut, taux, tauxMax, places, libres, occupees, reservees, horsService }] }.
 */
export function fetchHistoriqueOccupation(filtres = {}) {
  return appeler("/api/gestionnaire/occupation", filtres);
}

/**
 * GET /api/gestionnaire/places/{placeId}/historique : les statuts successifs d'une place sur la période.
 * Filtres facultatifs : { du, au } ("AAAA-MM-JJ", inclus ; 7 derniers jours par défaut, 31 jours au plus).
 * Renvoie { placeId, numero, type, zone, niveau, parkingId, parking, statutActuel, du, au, tauxOccupation,
 *   occupations, dureeMoyenneOccupationMinutes, periodes: [{ debut, fin, statut, minutes }] } (statut null : inconnu).
 */
export function fetchHistoriquePlace(placeId, filtres = {}) {
  return appeler(`/api/gestionnaire/places/${placeId}/historique`, filtres);
}
