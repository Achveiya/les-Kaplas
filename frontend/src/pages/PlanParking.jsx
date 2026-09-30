/**
 * Écran : Plan du parking
 * User Story : US6 – Consulter le plan du parking
 * Responsable : Daniel Murugarajah
 * Sprint : 1 — Statut : ❌ à faire (maquette de référence fournie, pas de code)
 *
 * Objectif
 * --------
 * Permettre au conducteur de consulter le plan interactif du parking par
 * niveau, avec sa place attribuée mise en évidence.
 *
 * Maquette de référence
 * -----------------------
 * https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT
 * → artboard "11. Plan du parking (US6)"
 *
 * API à utiliser (déjà prête côté backend, faite par Mélissa pour US1)
 * ------------------------------------------------------------------
 * GET /api/parkings/{id}/zones -> [{ id, code, nom, niveau, nbPlaces, nbPlacesLibres }]
 * GET /api/zones/{id}/places   -> [{ id, numero, statut, positionX, positionY }]
 *
 * Critères d'acceptation
 * -----------------------
 * - Sélecteur de niveau (chips "Niveau 0", "Niveau -1", ...)
 * - Grille/plan des places positionnées, colorées (libre/occupée/votre place)
 * - Légende claire en bas de l'écran
 *
 * Prompt IA prêt à l'emploi
 * ---------------------------
 * "Crée un composant React avec un sélecteur de niveau (chips), qui appelle
 * GET /api/zones/:zoneId/places pour le niveau sélectionné, affiche chaque
 * place en grille selon positionX/positionY, colorée en vert (libre), rouge
 * (occupée) ou bleu (la place de l'utilisateur, si un placeId courant est
 * fourni), avec une légende de couleurs en bas de l'écran."
 */
import React from "react";

export default function PlanParking() {
  // TODO: sélecteur niveau, fetch GET /api/zones/{id}/places, affichage grille
  return (
    <div>
      {/* TODO: implémenter selon la description ci-dessus */}
    </div>
  );
}
