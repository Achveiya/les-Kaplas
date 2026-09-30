/**
 * Écran : Connexion / inscription
 * User Story : US16 – Créer un compte / se connecter
 * Responsable : Achveiya Appudurai
 * Sprint : 1 — Statut : ❌ à faire (maquette de référence fournie, pas de code)
 *
 * Objectif
 * --------
 * Permettre au conducteur de créer un compte et de se connecter, pour
 * retrouver ses réservations, véhicules et moyens de paiement.
 *
 * Maquette de référence (inspiration visuelle uniquement — à adapter)
 * ------------------------------------------------------------------
 * https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT
 * → artboard "1. Connexion"
 *
 * API à créer (backend, sous-tâche "Authentification sécurisée")
 * ------------------------------------------------------------------
 * POST /api/auth/inscription  { nom, prenom, email, motDePasse } -> 201
 * POST /api/auth/connexion    { email, motDePasse } -> { token }
 * (mots de passe chiffrés/hashés côté serveur, jamais en clair)
 *
 * Critères d'acceptation
 * -----------------------
 * - Formulaire connexion (email, mot de passe) avec messages d'erreur clairs
 *   (email déjà utilisé, mot de passe faux)
 * - Lien vers l'inscription
 * - Après connexion, session sécurisée (jeton stocké) et redirection vers le dashboard
 *
 * Prompt IA prêt à l'emploi
 * ---------------------------
 * "Crée un composant React de connexion avec un formulaire email/mot de passe,
 * appelant POST /api/auth/connexion, affichant les erreurs de validation,
 * avec un lien 'Créer un compte' vers un second formulaire d'inscription
 * (nom, prénom, email, mot de passe). Stocke le jeton reçu (ex. dans le
 * localStorage ou un contexte React) et redirige vers /dashboard en cas de succès."
 */
import React from "react";

export default function Connexion() {
  // TODO: formulaire connexion/inscription, appel API, gestion du jeton
  return (
    <div>
      {/* TODO: implémenter selon la description ci-dessus */}
    </div>
  );
}
