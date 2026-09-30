/**
 * Écran : Contrôle d'accès — vérification plaque/badge
 * User Story : US10 – Vérifier l'accès d'un véhicule (plaque/badge)
 * Responsable : Achveiya Appudurai
 * Sprint : 1 — Statut : ❌ à faire (maquette de référence fournie, pas de code)
 *
 * Objectif
 * --------
 * Permettre à un agent de contrôle de vérifier l'accès d'un véhicule à une
 * zone via sa plaque ou son badge.
 *
 * Maquette de référence
 * -----------------------
 * https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT
 * → artboard "9. Contrôle - vérification (US10)"
 *
 * API à créer
 * -------------
 * GET /api/controle/verifier?plaque=AB-123-CD  -> { autorise: boolean, ... }
 * GET /api/controle/verifier?badge=BADGE-0001  -> { autorise: boolean, ... }
 * (vérifie en BDD un stationnement payé en cours, ou une autorisation badge)
 *
 * Critères d'acceptation
 * -----------------------
 * - Deux onglets : saisie par Plaque / par Badge
 * - Grand champ de saisie, lisible pour un usage terrain (gros texte)
 * - Bouton "Vérifier" -> appelle l'API puis navigue vers ControleResultat.jsx
 *   en lui passant le résultat
 *
 * Prompt IA prêt à l'emploi
 * ---------------------------
 * "Crée un composant React avec deux onglets (Plaque / Badge), un grand
 * champ de saisie centré, et un bouton 'Vérifier' qui appelle
 * GET /api/controle/verifier avec le paramètre plaque ou badge selon
 * l'onglet actif, puis navigue vers /controle-resultat en transmettant
 * la réponse (autorisé/refusé + infos véhicule)."
 */
import React from "react";

export default function ControleVerification() {
  // TODO: onglets plaque/badge, saisie, appel API de vérification
  return (
    <div>
      {/* TODO: implémenter selon la description ci-dessus */}
    </div>
  );
}
