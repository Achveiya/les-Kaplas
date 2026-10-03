/**
 * Écran : Confirmation de paiement + reçu
 * User Story : US2 – Payer le stationnement (sous-tâche "Écran de confirmation + reçu")
 * Responsable : Léo Wimart
 * Sprint : 1 — Statut : ❌ à faire (maquette de référence fournie, pas de code)
 *
 * Objectif
 * --------
 * Confirmer visuellement que le paiement a réussi, avec le montant et
 * l'heure de fin, et un reçu consultable.
 *
 * Maquette de référence
 * -----------------------
 * https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT
 * → artboard "6. Confirmation (US2)"
 *
 * API à utiliser
 * ---------------
 * GET /api/paiements/{id} -> { montant, statut, stationnement: { finPrevue, place } }
 *
 * Critères d'acceptation
 * -----------------------
 * - Confirmation visuelle claire (icône succès) avec montant et heure de fin
 * - Bouton "Voir le reçu" (PDF ou écran détaillé)
 * - Bouton "Voir mon stationnement" -> navigue vers StationnementActif.jsx
 *
 * Prompt IA prêt à l'emploi
 * ---------------------------
 * "Crée un composant React qui reçoit un paiementId en paramètre de route,
 * appelle GET /api/paiements/:id, affiche une icône de succès, le montant
 * payé, l'heure de fin du stationnement, et deux boutons : 'Voir le reçu'
 * et 'Voir mon stationnement' (navigue vers /stationnement-actif)."
 */
import React from "react";

export default function Confirmation() {
  // TODO: fetch GET /api/paiements/{id}, afficher récap + actions
  return (
    <div>
      {/* TODO: implémenter selon la description ci-dessus */}
    </div>
  );
}
