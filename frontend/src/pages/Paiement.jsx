/**
 * Écran : Paiement du stationnement
 * User Story : US2 – Payer le stationnement
 * Responsable : Léo Wimart
 * Sprint : 1 — Statut : ❌ à faire (maquette de référence fournie, pas de code)
 *
 * Objectif
 * --------
 * Permettre au conducteur de payer son stationnement depuis l'app, en mode
 * test pendant le Sprint 1 (CB / Apple Pay).
 *
 * Maquette de référence
 * -----------------------
 * https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT
 * → artboard "5. Paiement (US2)"
 *
 * API à créer (sous-tâche "Intégration du module de paiement")
 * ------------------------------------------------------------------
 * POST /api/paiements  { stationnementId, moyen, montant } -> { id, statut, referenceTransaction }
 * (prestataire de paiement en mode test — mock/sandbox, pas de vraie CB)
 *
 * Critères d'acceptation
 * -----------------------
 * - Choix de la durée (chips 30min/1h/2h/3h) avec calcul du prix en direct
 * - Choix du moyen de paiement (carte enregistrée ou Apple Pay)
 * - Bouton "Payer X €" -> crée le paiement, puis navigue vers Confirmation.jsx
 * - En cas d'échec du paiement, message d'erreur clair (pas de blocage silencieux)
 *
 * Prompt IA prêt à l'emploi
 * ---------------------------
 * "Crée un composant React de paiement avec des chips de durée (30min/1h/2h/3h)
 * qui recalculent le total (tarif horaire du parking x durée), un choix de
 * moyen de paiement (carte / Apple Pay), et un bouton qui appelle
 * POST /api/paiements avec le stationnementId, le moyen choisi et le montant,
 * puis redirige vers /confirmation en cas de succès ou affiche une erreur sinon."
 */
import React from "react";

export default function Paiement() {
  // TODO: sélection durée + moyen de paiement, appel POST /api/paiements
  return (
    <div>
      {/* TODO: implémenter selon la description ci-dessus */}
    </div>
  );
}
