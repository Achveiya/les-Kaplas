/**
 * Écran : Prolonger mon stationnement à distance
 * User Story : US17 – Prolonger mon stationnement à distance
 * Responsable : Guillaume Derville
 * Sprint : 1 — Statut : ❌ à faire (maquette de référence fournie, pas de code)
 *
 * Objectif
 * --------
 * Permettre de prolonger le stationnement depuis l'app sans retourner au
 * véhicule, en réutilisant le module de paiement de Léo (US2).
 *
 * Maquette de référence
 * -----------------------
 * https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT
 * → artboard "8. Prolongation (US17)"
 *
 * API à créer
 * -------------
 * PATCH /api/stationnements/{id}/prolonger  { minutes } -> { finPrevue }
 * (met à jour finPrevue en BDD + reprogramme l'alerte US4 ; réutilise
 *  POST /api/paiements de Léo pour le paiement complémentaire)
 *
 * Critères d'acceptation
 * -----------------------
 * - Choix de la durée à ajouter (+15 / +30 / +60 min)
 * - Affichage clair de la nouvelle heure de fin et du complément à payer
 * - Bouton "Confirmer la prolongation" -> appelle l'API puis revient à
 *   StationnementActif.jsx avec le nouveau temps restant
 *
 * Prompt IA prêt à l'emploi
 * ---------------------------
 * "Crée un composant React avec des chips (+15/+30/+60 min) qui recalculent
 * la nouvelle heure de fin et le complément à payer (tarif horaire x durée
 * ajoutée), et un bouton 'Confirmer la prolongation' qui appelle
 * PATCH /api/stationnements/:id/prolonger puis redirige vers
 * /stationnement-actif."
 */
import React from "react";

export default function Prolongation() {
  // TODO: choix durée à ajouter, appel PATCH /api/stationnements/{id}/prolonger
  return (
    <div>
      {/* TODO: implémenter selon la description ci-dessus */}
    </div>
  );
}
