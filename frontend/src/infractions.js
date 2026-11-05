// US13 - Verbalisation d'un véhicule et US14 - historique des infractions, par un agent.
// Les appels portent le jeton de la session de l'agent.
import { ErreurControle } from "./controle";
import { jetonSession, oublierSession } from "./session";

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";

/** Libellés des motifs (MotifInfraction côté serveur), dans l'ordre des filtres. */
export const MOTIFS = {
  STATIONNEMENT_EXPIRE: "Dépassement de temps",
  AUCUN_STATIONNEMENT: "Absence de paiement ou de réservation",
  STATIONNEMENT_GENANT: "Stationnement gênant",
  PLACE_NON_AUTORISEE: "Place réservée occupée sans droit",
  AUTRE: "Autre motif",
};

/** US13 - Où en est l'envoi de l'infraction à l'API de verbalisation à distance (StatutTransmission côté serveur). */
export const TRANSMISSIONS = {
  EN_ATTENTE: "Transmission en attente",
  TRANSMISE: "Transmise",
  REJETEE: "Refusée par le service distant",
  ECHEC: "Transmission en échec",
};

/** Libellés des statuts (StatutInfraction côté serveur). */
export const STATUTS = {
  EMISE: "Émise",
  PAYEE: "Payée",
  CONTESTEE: "Contestée",
  ANNULEE: "Annulée",
};

/**
 * GET /api/infractions : une page de l'historique, de la plus récente à la plus ancienne.
 * Filtres facultatifs : { zoneId, parkingId, motif, du, au, plaque, page, taille } (du / au : "AAAA-MM-JJ", inclus).
 * Renvoie { infractions, page, taille, total, totalPages }.
 */
export function fetchHistoriqueInfractions(filtres = {}) {
  return appeler("/api/infractions", filtres);
}

/**
 * GET /api/infractions/par-zone : le nombre d'infractions de chaque zone sur la période, détaillé par motif
 * (zones sans infraction comprises). Filtres facultatifs : { parkingId, du, au }.
 */
export function fetchInfractionsParZone(filtres = {}) {
  return appeler("/api/infractions/par-zone", filtres);
}

/**
 * US13 - POST /api/infractions : verbalise un véhicule. `demande` : { plaque, motif, zoneId?, placeId?, commentaire? }.
 * L'infraction est enregistrée puis envoyée à l'API de verbalisation à distance ; la réponse dit où en est l'envoi
 * (statutTransmission, referenceExterne = numéro d'avis). Lève une ErreurControle (code et message) sinon.
 */
export function verbaliser(demande) {
  return appeler("/api/infractions", {}, { method: "POST", corps: demande });
}

/** US13 - GET /api/infractions/{id} : une infraction et l'état de sa transmission. */
export function fetchInfraction(infractionId) {
  return appeler(`/api/infractions/${infractionId}`);
}

/** US13 - POST /api/infractions/{id}/transmission : renvoie tout de suite une infraction en attente ou en échec. */
export function retransmettre(infractionId) {
  return appeler(`/api/infractions/${infractionId}/transmission`, {}, { method: "POST" });
}

/**
 * US11 - GET /api/agent/tableau-de-bord : écran d'accueil de l'agent. Renvoie
 * { genereLe, journee: { infractionsRelevees, montantTotal, infractionsEquipe, aReprendre, infractionsAReprendre },
 *   totalAControler, aControler: [véhicules au stationnement expiré], occupation: [parkings avec leurs zones] }.
 */
export function fetchTableauDeBord() {
  return appeler("/api/agent/tableau-de-bord");
}

/** US13 - GET /api/infractions/bareme : [{ motif, montant }], le montant de l'amende de chaque motif. */
export function fetchBareme() {
  return appeler("/api/infractions/bareme");
}

/**
 * Appel d'une route réservée aux agents ou aux gestionnaires, avec le jeton de la session. Aussi utilisé par le suivi
 * de l'occupation (US12, occupation.js). Lève une ErreurControle (code et message) en cas d'échec.
 */
export async function appeler(chemin, filtres = {}, { method = "GET", corps } = {}) {
  const parametres = new URLSearchParams();
  Object.entries(filtres).forEach(([cle, valeur]) => {
    if (valeur !== undefined && valeur !== null && valeur !== "") parametres.set(cle, valeur);
  });
  const requete = parametres.toString();
  const jeton = jetonSession();
  const enTetes = jeton ? { Authorization: `Bearer ${jeton}` } : {};
  if (corps !== undefined) enTetes["Content-Type"] = "application/json";
  let reponse;
  try {
    reponse = await fetch(`${API_BASE_URL}${chemin}${requete ? `?${requete}` : ""}`, {
      method,
      headers: enTetes,
      body: corps === undefined ? undefined : JSON.stringify(corps),
    });
  } catch {
    throw new ErreurControle("SERVEUR_INJOIGNABLE", "Le serveur est injoignable : réessayez dans un instant.");
  }
  const contenu = await reponse.json().catch(() => null);
  if (reponse.ok && contenu) return contenu;
  if (reponse.status === 401) {
    oublierSession();
    throw new ErreurControle("NON_AUTHENTIFIE", "Votre session a expiré : reconnectez-vous.");
  }
  if (reponse.status >= 500 || !contenu?.code) {
    throw new ErreurControle("SERVEUR_INJOIGNABLE", "Le serveur est injoignable : réessayez dans un instant.");
  }
  throw new ErreurControle(contenu.code, contenu.message);
}

/**
 * Photo de preuve : réduite dans le navigateur (1600 px de côté au plus, JPEG) avant l'envoi, pour qu'une photo de
 * téléphone de plusieurs Mo parte vite, même en 4G. PUT /api/infractions/{id}/photo.
 */
export async function envoyerPhoto(infractionId, fichier) {
  const image = await reduirePhoto(fichier);
  const corps = new FormData();
  corps.append("photo", image, "preuve.jpg");
  const jeton = jetonSession();
  const reponse = await fetch(`${API_BASE_URL}/api/infractions/${infractionId}/photo`, {
    method: "PUT",
    headers: jeton ? { Authorization: `Bearer ${jeton}` } : {},
    body: corps,
  });
  if (!reponse.ok) throw new ErreurControle("PHOTO_REFUSEE", "La photo n'a pas pu être jointe à l'infraction.");
}

/** La photo de preuve d'une infraction, en adresse locale (blob:) à afficher dans une balise img. */
export async function urlPhoto(infractionId) {
  const jeton = jetonSession();
  const reponse = await fetch(`${API_BASE_URL}/api/infractions/${infractionId}/photo`, {
    headers: jeton ? { Authorization: `Bearer ${jeton}` } : {},
  });
  if (!reponse.ok) throw new ErreurControle("PHOTO_ABSENTE", "Photo indisponible.");
  return URL.createObjectURL(await reponse.blob());
}

function reduirePhoto(fichier, cote = 1600) {
  return new Promise((resoudre) => {
    const url = URL.createObjectURL(fichier);
    const image = new Image();
    image.onload = () => {
      const echelle = Math.min(1, cote / Math.max(image.width, image.height));
      const toile = document.createElement("canvas");
      toile.width = Math.round(image.width * echelle);
      toile.height = Math.round(image.height * echelle);
      toile.getContext("2d").drawImage(image, 0, 0, toile.width, toile.height);
      URL.revokeObjectURL(url);
      toile.toBlob((blob) => resoudre(blob ?? fichier), "image/jpeg", 0.82);
    };
    // Format que le navigateur ne sait pas lire (HEIC sur certains ordinateurs) : envoyé tel quel.
    image.onerror = () => {
      URL.revokeObjectURL(url);
      resoudre(fichier);
    };
    image.src = url;
  });
}
