/**
 * Écran : Contrôle d'accès — résultat autorisé/refusé
 * User Story : US10 – Vérifier l'accès d'un véhicule (sous-tâche "Écran agent : résultat")
 * Responsable : Achveiya Appudurai
 * Sprint : 1 — Statut : ❌ à faire (maquette de référence fournie, pas de code)
 *
 * Objectif
 * --------
 * Afficher clairement à l'agent si le véhicule contrôlé est autorisé
 * (stationnement payé en cours) ou refusé.
 *
 * Maquette de référence
 * -----------------------
 * https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT
 * → artboard "10. Contrôle - résultat (US10)"
 *
 * Données attendues (reçues depuis ControleVerification.jsx)
 * ---------------------------------------------------------------
 * { autorise: boolean, plaque, zone, place, stationnementValideJusqua, controleA }
 *
 * Critères d'acceptation
 * -----------------------
 * - Résultat en vert (autorisé) ou rouge (refusé), très lisible même en
 *   extérieur / plein soleil (grand contraste)
 * - Infos du véhicule et de la place contrôlée affichées
 * - Bouton "Nouveau contrôle" -> revient à ControleVerification.jsx
 *
 * Prompt IA prêt à l'emploi
 * ---------------------------
 * "Crée un composant React qui reçoit le résultat d'un contrôle (autorisé/
 * refusé, plaque, zone, place, heure de validité) via les props ou l'état
 * de navigation (react-router), affiche un grand bandeau vert si autorisé
 * ou rouge si refusé avec une icône, les infos du véhicule et de la place,
 * et un bouton 'Nouveau contrôle' qui revient à /controle-verification."
 */
import React from "react";

export default function ControleResultat() {
  // TODO: afficher résultat autorisé/refusé + infos véhicule
  return (
    <div>
      {/* TODO: implémenter selon la description ci-dessus */}
    </div>
  );
}
