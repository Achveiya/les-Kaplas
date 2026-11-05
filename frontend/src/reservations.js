// US5 - Réservation d'une place à l'avance par le conducteur connecté (SCRUM-60).
// Les appels portent le jeton de sa session ; les règles reprennent celles du serveur (ReservationService).
import { jetonSession, oublierSession } from "./session";

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";

/** Délai laissé au conducteur pour se présenter après le début de son créneau, en minutes. */
export const DELAI_PRESENTATION_MIN = 15;
/** Une place se réserve au plus ce nombre d'heures à l'avance. */
export const AVANCE_MAX_HEURES = 24;
export const DUREE_MIN_MINUTES = 30;
export const DUREE_MAX_MINUTES = 24 * 60;

/** Libellés des statuts (StatutReservation côté serveur). */
export const STATUTS_RESERVATION = {
  CONFIRMEE: "En cours",
  HONOREE: "Utilisée",
  ANNULEE: "Annulée",
  EXPIREE: "Expirée",
};

/**
 * Erreur d'un appel de réservation : `code` stable (ex. "PLACE_INDISPONIBLE") pour adapter l'écran, et `message`
 * en français, prêt à afficher. Aucun code technique n'est montré au conducteur.
 */
export class ErreurReservation extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

/** Message affiché pour chaque code du serveur ; pour un créneau invalide, c'est le serveur qui précise la raison. */
const MESSAGES = {
  PLACE_REQUISE: "Aucune place n'a été choisie.",
  PLACE_INCONNUE: "Cette place n'existe pas ou n'existe plus.",
  PLACE_INDISPONIBLE: "Cette place vient d'être prise par un autre conducteur.",
  RESERVATION_EN_COURS: "Vous avez déjà une réservation en cours : annulez-la avant d'en faire une autre.",
  RESERVATION_INCONNUE: "Cette réservation est introuvable.",
  RESERVE_AUX_CONDUCTEURS: "La réservation d'une place est réservée aux comptes conducteur.",
  NON_AUTHENTIFIE: "Votre session a expiré : reconnectez-vous pour continuer.",
  SERVEUR_INJOIGNABLE: "Le serveur est injoignable pour le moment. Vérifiez votre connexion et réessayez.",
};
const MESSAGE_PAR_DEFAUT = "La demande n'a pas pu aboutir. Réessayez dans un instant.";

/**
 * POST /api/reservations : réserve la place sur le créneau. `debut` est une Date ; elle est envoyée en heure locale,
 * à la minute. Renvoie la réservation confirmée (référence, créneau, limite de présentation).
 */
export function reserver({ placeId, debut, dureeMinutes, moyen, numeroCarte }) {
  return appeler("/api/reservations", {
    method: "POST",
    corps: { placeId, debut: heureLocaleIso(debut), dureeMinutes, moyen, numeroCarte },
  });
}

/** Le conducteur est arrivé : le stationnement démarre jusqu'à la fin du créneau déjà payé. Renvoie le reçu. */
export function arriverReservation(reservationId) {
  return appeler(`/api/reservations/${reservationId}/arrivee`, { method: "POST" });
}

/** Annulation remboursée jusqu'à 30 min avant l'arrivée (règle du serveur). */
export const DELAI_ANNULATION_GRATUITE_MIN = 30;

/** « À venir » tant que le créneau n'a pas commencé, « En cours » ensuite. */
export function libelleStatut(reservation, maintenant = Date.now()) {
  if (reservation.statut === "CONFIRMEE") return new Date(reservation.debut) > maintenant ? "À venir" : "En cours";
  return STATUTS_RESERVATION[reservation.statut] ?? reservation.statut;
}

/** GET /api/reservations : les réservations du conducteur, de la plus récente à la plus ancienne. */
export function fetchMesReservations() {
  return appeler("/api/reservations");
}

/** GET /api/reservations/{id} : une réservation du conducteur. */
export function fetchReservation(reservationId) {
  // Un identifiant qui n'est pas un nombre (adresse modifiée à la main) ne désigne aucune réservation.
  if (!/^\d+$/.test(String(reservationId))) {
    return Promise.reject(new ErreurReservation("RESERVATION_INCONNUE", MESSAGES.RESERVATION_INCONNUE));
  }
  return appeler(`/api/reservations/${encodeURIComponent(reservationId)}`);
}

/** DELETE /api/reservations/{id} : annule la réservation ; la place redevient libre. */
export function annulerReservation(reservationId) {
  return appeler(`/api/reservations/${encodeURIComponent(reservationId)}`, { method: "DELETE" });
}

/** La réservation en cours du conducteur parmi les siennes (il en a une au plus) ; undefined sinon. */
export function reservationEnCours(reservations) {
  return (reservations ?? []).find((reservation) => reservation.statut === "CONFIRMEE");
}

/** Une réservation expirée reste signalée pendant ce délai après son expiration. */
const RAPPEL_EXPIRATION_MS = 24 * 3_600_000;
const CLE_EXPIRATIONS_VUES = "parkandsee.expirationsVues";
const CLE_EXPIRATIONS_NOTIFIEES = "parkandsee.expirationsNotifiees";

/**
 * US5 - Les réservations expirées depuis moins de 24 h que le conducteur n'a pas encore écartées, de la plus
 * récente à la plus ancienne. Le serveur les expire de lui-même (SCRUM-61) ; l'écran ne fait que les signaler.
 */
export function expirationsASignaler(reservations, maintenant = Date.now()) {
  const vues = lireIds(CLE_EXPIRATIONS_VUES);
  return (reservations ?? [])
    .filter((r) => r.statut === "EXPIREE" && r.clotureeLe && !vues.has(r.id))
    .filter((r) => maintenant - new Date(r.clotureeLe).getTime() < RAPPEL_EXPIRATION_MS)
    .sort((a, b) => new Date(b.clotureeLe) - new Date(a.clotureeLe));
}

/** Le conducteur a fermé le rappel de ces réservations expirées : il ne s'affiche plus dans ce navigateur. */
export function marquerExpirationsVues(reservations) {
  ajouterIds(CLE_EXPIRATIONS_VUES, reservations.map((r) => r.id));
}

/**
 * Notification du navigateur pour une réservation expirée, une seule fois par réservation, si le conducteur a déjà
 * autorisé les notifications (demandées par l'alerte de fin de stationnement). Sans autorisation, rien n'est demandé.
 */
export function notifierExpiration(reservation, texte) {
  try {
    if (typeof Notification === "undefined" || Notification.permission !== "granted") return;
    const notifiees = lireIds(CLE_EXPIRATIONS_NOTIFIEES);
    if (notifiees.has(reservation.id)) return;
    new Notification("Réservation expirée", { body: texte, tag: `reservation-${reservation.id}` });
    ajouterIds(CLE_EXPIRATIONS_NOTIFIEES, [reservation.id]);
  } catch {
    // Notifications indisponibles (navigateur, mode privé...) : le bandeau suffit.
  }
}

function lireIds(cle) {
  try {
    return new Set(JSON.parse(localStorage.getItem(cle)) ?? []);
  } catch {
    return new Set();
  }
}

function ajouterIds(cle, ids) {
  try {
    // Seules les 50 dernières sont gardées : la liste ne grossit pas sans fin.
    const tous = [...new Set([...lireIds(cle), ...ids])].slice(-50);
    localStorage.setItem(cle, JSON.stringify(tous));
  } catch {
    // Stockage indisponible : le rappel réapparaîtra simplement au prochain chargement.
  }
}

/** L'heure limite de présentation pour une arrivée donnée (Date ou millisecondes) ; renvoie des millisecondes. */
export function limitePresentation(debut) {
  return new Date(debut).getTime() + DELAI_PRESENTATION_MIN * 60_000;
}

/**
 * Vérifie le créneau avant l'envoi, avec les règles du serveur. Renvoie le message à afficher, ou null s'il est
 * valide. `debut` : Date ; `maintenant` : millisecondes.
 */
export function erreurCreneau(debut, dureeMinutes, maintenant = Date.now()) {
  if (!(debut instanceof Date) || Number.isNaN(debut.getTime())) return "Indiquez votre heure d'arrivée.";
  // Même tolérance que le serveur : un créneau qui commence « maintenant » reste valide le temps de l'envoi.
  if (debut.getTime() < maintenant - 4 * 60_000) return "L'heure d'arrivée est déjà passée.";
  if (debut.getTime() > maintenant + AVANCE_MAX_HEURES * 3_600_000) {
    return `Une place se réserve au plus ${AVANCE_MAX_HEURES} heures à l'avance.`;
  }
  if (!Number.isInteger(dureeMinutes) || dureeMinutes < DUREE_MIN_MINUTES || dureeMinutes > DUREE_MAX_MINUTES) {
    return `La durée va de ${DUREE_MIN_MINUTES} minutes à ${DUREE_MAX_MINUTES / 60} heures.`;
  }
  return null;
}

/** Date au format attendu par le serveur : heure locale, sans fuseau, à la minute (ex. "2026-10-13T18:45"). */
export function heureLocaleIso(date) {
  const deux = (n) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${deux(date.getMonth() + 1)}-${deux(date.getDate())}T${deux(date.getHours())}:${deux(date.getMinutes())}`;
}

async function appeler(chemin, { method = "GET", corps } = {}) {
  const jeton = jetonSession();
  if (!jeton) throw new ErreurReservation("NON_AUTHENTIFIE", MESSAGES.NON_AUTHENTIFIE);
  let reponse;
  try {
    reponse = await fetch(`${API_BASE_URL}${chemin}`, {
      method,
      headers: { Authorization: `Bearer ${jeton}`, ...(corps ? { "Content-Type": "application/json" } : {}) },
      body: corps ? JSON.stringify(corps) : undefined,
    });
  } catch {
    throw new ErreurReservation("SERVEUR_INJOIGNABLE", MESSAGES.SERVEUR_INJOIGNABLE);
  }
  const contenu = await reponse.json().catch(() => null);
  if (reponse.ok && contenu) return contenu;
  if (reponse.status === 401) {
    // Le serveur ne reconnaît plus la session : elle est fermée ici aussi.
    oublierSession();
    throw new ErreurReservation("NON_AUTHENTIFIE", MESSAGES.NON_AUTHENTIFIE);
  }
  // Erreur 5xx, ou réponse qui ne vient pas de l'API (serveur arrêté derrière le relais de développement).
  if (reponse.status >= 500 || !contenu?.code) {
    throw new ErreurReservation("SERVEUR_INJOIGNABLE", MESSAGES.SERVEUR_INJOIGNABLE);
  }
  // Utilise le message d'erreur précis renvoyé par le serveur S'IL existe, sinon le dictionnaire local ou le message par défaut.
  throw new ErreurReservation(contenu.code, contenu.message || MESSAGES[contenu.code] || MESSAGE_PAR_DEFAUT);
}
