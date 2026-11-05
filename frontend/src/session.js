// US16 - Compte et session du conducteur.
// Le jeton de session reçu à la connexion est gardé dans le navigateur (localStorage) pour que la session
// survive à un rechargement de la page, et renvoyé dans l'en-tête "Authorization: Bearer <jeton>".
// Le mot de passe n'est jamais conservé : il n'est envoyé qu'au moment de l'inscription ou de la connexion.
import { useSyncExternalStore } from "react";

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";
const CLE_SESSION = "parkandsee.session";
const CLE_INVITE = "parkandsee.invite";

/**
 * E-mail du compte de démonstration du jeu de données de test (DonneesDeTest.java).
 * Son mot de passe n'est pas dans le code de l'application : il est défini avec les données de test.
 */
export const EMAIL_COMPTE_DEMO = "camille.martin@example.com";
/** E-mail de l'agent de contrôle du jeu de données de test (US10) ; même mot de passe de test. */
export const EMAIL_AGENT_DEMO = "sami.durand@example.com";
/** E-mail du gestionnaire du jeu de données de test (US12) ; même mot de passe de test. */
export const EMAIL_GESTIONNAIRE_DEMO = "nathalie.roux@example.com";

/** Erreur d'un appel de compte : `code` stable (ex. "EMAIL_DEJA_UTILISE"), `message` à afficher, `statut` HTTP. */
export class ErreurCompte extends Error {
  constructor(code, message, statut) {
    super(message);
    this.code = code;
    this.statut = statut;
  }
}

/** Session courante : { jeton, utilisateur } ou null. */
let session = lireSession();
const abonnes = new Set();

function lireSession() {
  try {
    const lue = JSON.parse(localStorage.getItem(CLE_SESSION));
    return lue?.jeton && lue?.utilisateur ? lue : null;
  } catch {
    return null;
  }
}

function definirSession(nouvelle) {
  session = nouvelle;
  try {
    if (nouvelle) localStorage.setItem(CLE_SESSION, JSON.stringify(nouvelle));
    else localStorage.removeItem(CLE_SESSION);
  } catch {
    // Stockage indisponible (navigation privée...) : la session dure le temps de l'onglet.
  }
  abonnes.forEach((abonne) => abonne());
}

function abonner(abonne) {
  abonnes.add(abonne);
  return () => abonnes.delete(abonne);
}

/** La session courante ({ jeton, utilisateur }) ou null ; le composant se met à jour quand elle change. */
export function useSession() {
  return useSyncExternalStore(abonner, () => session);
}

/** Le jeton de la session courante, à joindre aux appels faits au nom du conducteur connecté ; null sans session. */
export function jetonSession() {
  return session?.jeton ?? null;
}

/** Le conducteur connecté ({ prenom, nom, email... }) ou null, hors d'un composant React. */
export function utilisateurSession() {
  return session?.utilisateur ?? null;
}

/** Ferme la session dans le navigateur : le serveur vient de la refuser (jeton expiré ou fermé ailleurs). */
export function oublierSession() {
  definirSession(null);
}

/** Le visiteur a choisi « Continuer sans compte » : l'écran de connexion ne lui est plus imposé dans cet onglet. */
export function estInvite() {
  try {
    return sessionStorage.getItem(CLE_INVITE) === "oui";
  } catch {
    return false;
  }
}

export function continuerSansCompte() {
  try {
    sessionStorage.setItem(CLE_INVITE, "oui");
  } catch {
    // Sans stockage, le choix n'est simplement pas mémorisé.
  }
}

async function appeler(chemin, { methode = "GET", corps, jeton } = {}) {
  let reponse;
  try {
    reponse = await fetch(`${API_BASE_URL}${chemin}`, {
      method: methode,
      headers: {
        ...(corps ? { "Content-Type": "application/json" } : {}),
        ...(jeton ? { Authorization: `Bearer ${jeton}` } : {}),
      },
      body: corps ? JSON.stringify(corps) : undefined,
    });
  } catch {
    throw new ErreurCompte("SERVEUR_INJOIGNABLE", "Le serveur est injoignable pour le moment.", 0);
  }
  const donnees = reponse.status === 204 ? null : await reponse.json().catch(() => null);
  if (reponse.ok) return donnees;
  if (reponse.status >= 500) throw new ErreurCompte("SERVEUR_INJOIGNABLE", "Le serveur est injoignable pour le moment.", reponse.status);
  throw new ErreurCompte(donnees?.code ?? "ERREUR", donnees?.message ?? "La demande n'a pas pu aboutir.", reponse.status);
}

/** POST /api/auth/inscription : crée le compte et ouvre la session. */
export async function inscrire({ prenom, nom, email, motDePasse }) {
  const ouverte = await appeler("/api/auth/inscription", { methode: "POST", corps: { prenom, nom, email, motDePasse } });
  definirSession({ jeton: ouverte.jeton, utilisateur: ouverte.utilisateur });
  return ouverte.utilisateur;
}

/** POST /api/auth/connexion : ouvre la session ; ErreurCompte "IDENTIFIANTS_INCORRECTS" sinon. */
export async function seConnecter({ email, motDePasse }) {
  const ouverte = await appeler("/api/auth/connexion", { methode: "POST", corps: { email, motDePasse } });
  definirSession({ jeton: ouverte.jeton, utilisateur: ouverte.utilisateur });
  return ouverte.utilisateur;
}

// US15 - Connexion par le compte professionnel (SSO OpenID Connect). Le navigateur part vers le fournisseur
// d'identité par /api/auth/sso/autorisation ; au retour, le serveur renvoie vers /connexion/sso?code=… et ce code à
// usage unique est échangé ici contre une session ordinaire.

/** GET /api/auth/sso/config : { actif, libelle }. Le SSO n'est pas proposé si le serveur ne répond pas. */
export async function fetchConfigurationSso() {
  try {
    return await appeler("/api/auth/sso/config");
  } catch {
    return { actif: false, libelle: null };
  }
}

/** L'adresse qui lance la connexion par le compte professionnel (navigation complète, pas un appel fetch). */
export function adresseConnexionSso() {
  return `${API_BASE_URL}/api/auth/sso/autorisation`;
}

/** POST /api/auth/sso/echange : ouvre la session du compte professionnel ; ErreurCompte "CODE_SSO_INVALIDE" sinon. */
export async function echangerCodeSso(code) {
  const ouverte = await appeler("/api/auth/sso/echange", { methode: "POST", corps: { code } });
  definirSession({ jeton: ouverte.jeton, utilisateur: ouverte.utilisateur });
  return ouverte.utilisateur;
}

/** POST /api/auth/deconnexion : ferme la session côté serveur, puis dans le navigateur (même si le serveur ne répond pas). */
export async function seDeconnecter() {
  const jeton = session?.jeton;
  definirSession(null);
  if (jeton) await appeler("/api/auth/deconnexion", { methode: "POST", jeton }).catch(() => {});
}

/**
 * GET /api/auth/moi : au démarrage, vérifie que la session gardée dans le navigateur est toujours valide.
 * Elle est fermée si le serveur la refuse ; elle est conservée telle quelle si le serveur est injoignable.
 */
export async function verifierSession() {
  if (!session) return;
  const { jeton } = session;
  try {
    const utilisateur = await appeler("/api/auth/moi", { jeton });
    if (session?.jeton === jeton) definirSession({ jeton, utilisateur });
  } catch (erreur) {
    if (erreur.statut === 401 && session?.jeton === jeton) definirSession(null);
  }
}

/** PATCH /api/auth/moi : modifie le prénom, le nom et l'e-mail du compte. */
export async function modifierProfil({ prenom, nom, email }) {
  const { jeton } = session;
  const utilisateur = await appelerAvecSession("/api/auth/moi", { methode: "PATCH", corps: { prenom, nom, email }, jeton });
  definirSession({ jeton, utilisateur });
  return utilisateur;
}

/** PATCH /api/auth/moi/mot-de-passe : l'ancien mot de passe est exigé. */
export async function changerMotDePasse({ ancienMotDePasse, nouveauMotDePasse }) {
  await appelerAvecSession("/api/auth/moi/mot-de-passe", {
    methode: "PATCH",
    corps: { ancienMotDePasse, nouveauMotDePasse },
    jeton: session.jeton,
  });
}

/** GET /api/auth/moi/paiements : les paiements rattachés au compte, du plus récent au plus ancien. */
export function fetchMesPaiements() {
  return appelerAvecSession("/api/auth/moi/paiements", { jeton: session?.jeton });
}

/** Appel réservé à un compte connecté : si le serveur ne reconnaît plus la session, elle est fermée ici aussi. */
async function appelerAvecSession(chemin, options) {
  try {
    return await appeler(chemin, options);
  } catch (erreur) {
    if (erreur.statut === 401) definirSession(null);
    throw erreur;
  }
}
