// US10 - Contrôle d'un véhicule par un agent. Les appels portent le jeton de la session de l'agent.
import { jetonSession, oublierSession } from "./session";

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";

/** Rôles autorisés à contrôler (les mêmes que côté serveur, ControleController). */
const ROLES_CONTROLE = ["AGENT", "GESTIONNAIRE"];

export function peutControler(utilisateur) {
  return ROLES_CONTROLE.includes(utilisateur?.role);
}

/** Plaque française actuelle (SIV), une fois les espaces et les tirets retirés : AA123AA. */
const PLAQUE = /^[A-Z]{2}\d{3}[A-Z]{2}$/;

/** "ab 123-cd" -> "AB-123-CD" ; null si la saisie n'a pas le format d'une plaque. */
export function normaliserPlaque(saisie) {
  const compacte = (saisie ?? "").replace(/[\s-]/g, "").toUpperCase();
  return PLAQUE.test(compacte) ? `${compacte.slice(0, 2)}-${compacte.slice(2, 5)}-${compacte.slice(5)}` : null;
}

/**
 * Erreur d'un contrôle : `code` stable ("PLAQUE_INVALIDE", "VEHICULE_INCONNU", "NON_AUTHENTIFIE", "ACCES_REFUSE",
 * "SERVEUR_INJOIGNABLE") et `message` à afficher à l'agent.
 */
export class ErreurControle extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

/**
 * GET /api/controle/verifier?plaque=AB-123-CD : le véhicule, son statut (EN_REGLE / EN_INFRACTION), le motif de
 * l'infraction et le stationnement contrôlé. Lève une ErreurControle si la plaque est mal saisie (400), inconnue
 * (404), ou si la session n'est plus celle d'un agent (401, 403).
 */
export async function verifierPlaque(plaque) {
  const jeton = jetonSession();
  let reponse;
  try {
    reponse = await fetch(`${API_BASE_URL}/api/controle/verifier?plaque=${encodeURIComponent(plaque)}`, {
      headers: jeton ? { Authorization: `Bearer ${jeton}` } : {},
    });
  } catch {
    throw new ErreurControle("SERVEUR_INJOIGNABLE", "Le serveur est injoignable : le contrôle n'a pas pu être fait.");
  }
  const corps = await reponse.json().catch(() => null);
  if (reponse.ok && corps) return corps;
  if (reponse.status === 401) {
    oublierSession();
    throw new ErreurControle("NON_AUTHENTIFIE", "Votre session a expiré : reconnectez-vous.");
  }
  if (reponse.status >= 500 || !corps?.code) {
    throw new ErreurControle("SERVEUR_INJOIGNABLE", "Le serveur est injoignable : le contrôle n'a pas pu être fait.");
  }
  throw new ErreurControle(corps.code, corps.message);
}
