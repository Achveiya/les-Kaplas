/**
 * Écran : Stationnement en cours + alerte d'expiration
 * User Story : US4 – Alerte d'expiration
 * Responsable : Guillaume Derville
 * Sprint : 1 — Statut : ❌ à faire (maquette de référence fournie, pas de code)
 *
 * Objectif
 * --------
 * Afficher le compte à rebours du stationnement en cours, et déclencher une
 * alerte quelques minutes avant l'expiration pour éviter une amende.
 *
 * Maquette de référence
 * -----------------------
 * https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT
 * → artboard "7. Stationnement actif (US4)"
 *
 * API à utiliser / créer
 * -------------------------
 * GET /api/stationnements/{id} -> { place, vehicule, debut, finPrevue, statut }
 * (le déclenchement de la notification push est géré côté backend par un
 *  traitement planifié — sous-tâche "Service de rappel avant expiration" ;
 *  côté front, il suffit d'afficher le compte à rebours et un état "alerte"
 *  quand il reste peu de temps)
 *
 * Critères d'acceptation
 * -----------------------
 * - Compte à rebours en temps réel jusqu'à finPrevue
 * - Bandeau d'alerte visible quand il reste moins de X minutes
 * - Bouton "Prolonger" -> navigue vers Prolongation.jsx
 *
 * Prompt IA prêt à l'emploi
 * ---------------------------
 * "Crée un composant React qui appelle GET /api/stationnements/:id, calcule
 * le temps restant jusqu'à finPrevue avec un setInterval (mise à jour chaque
 * seconde), affiche ce compte à rebours dans une grande carte, affiche un
 * bandeau d'alerte orange si le temps restant est inférieur à 10 minutes,
 * et un bouton 'Prolonger' qui navigue vers /prolongation."
 */
import React from "react";

export default function StationnementActif() {
  // TODO: fetch GET /api/stationnements/{id}, countdown temps réel, alerte
  return (
    <div>
      {/* TODO: implémenter selon la description ci-dessus */}
    </div>
  );
}
