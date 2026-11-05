// SCRUM-34 - Synchroniser ses réservations avec son calendrier professionnel.
//
// L'utilisateur connecte son calendrier une fois (SCRUM-77) : le serveur lui donne une adresse d'abonnement secrète
// au format iCalendar. Google Agenda, Outlook ou Apple Calendrier relisent cette adresse régulièrement : chaque
// réservation y apparaît toute seule, et une annulation met l'événement à jour (SCRUM-78).
import { jetonSession, oublierSession } from "./session";

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";

/** Les calendriers proposés (FournisseurCalendrier côté serveur). */
export const FOURNISSEURS = [
  { code: "GOOGLE", libelle: "Google Agenda" },
  { code: "OUTLOOK", libelle: "Outlook" },
  { code: "APPLE", libelle: "Apple Calendrier" },
  { code: "AUTRE", libelle: "Autre (Thunderbird…)" },
];

export function libelleFournisseur(code) {
  return FOURNISSEURS.find((f) => f.code === code)?.libelle ?? code;
}

export class ErreurCalendrier extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

const MESSAGE_SERVEUR = "Le serveur ne répond pas. Réessayez dans un instant.";
const MESSAGE_SESSION = "Votre session a expiré : reconnectez-vous.";

/** L'adresse complète de l'abonnement, à partir du chemin renvoyé par le serveur. */
export function adresseAbsolue(chemin) {
  return new URL(chemin, API_BASE_URL || window.location.origin).href;
}

/**
 * Le lien qui ouvre l'ajout de l'abonnement dans le calendrier choisi. Google et Outlook vont chercher l'adresse
 * depuis Internet ; Apple Calendrier et Thunderbird ouvrent le lien webcal:// directement.
 */
export function lienAbonnement(fournisseur, adresse) {
  const webcal = adresse.replace(/^https?:/, "webcal:");
  if (fournisseur === "GOOGLE") {
    return `https://calendar.google.com/calendar/r?cid=${encodeURIComponent(webcal)}`;
  }
  if (fournisseur === "OUTLOOK") {
    return `https://outlook.office.com/calendar/0/addfromweb?url=${encodeURIComponent(adresse)}&name=${encodeURIComponent("Park & See")}`;
  }
  return webcal;
}

/** L'état de la connexion : { connecte, fournisseur, connecteLe, derniereSynchroLe }. */
export function fetchCalendrier() {
  return appeler("/api/calendrier");
}

/** Connecte (ou reconnecte) le calendrier ; la réponse contient `adresseFlux`, montrée une seule fois. */
export function connecterCalendrier(fournisseur) {
  return appeler("/api/calendrier", { method: "POST", corps: { fournisseur } });
}

export function deconnecterCalendrier() {
  return appeler("/api/calendrier", { method: "DELETE" });
}

/** Télécharge une réservation en fichier .ics, à ouvrir dans n'importe quel calendrier. */
export async function telechargerReservationIcs(reservationId) {
  const reponse = await requete(`/api/calendrier/reservations/${reservationId}.ics`);
  const fichier = await reponse.blob();
  const url = URL.createObjectURL(fichier);
  const lien = document.createElement("a");
  lien.href = url;
  lien.download = `reservation-${reservationId}.ics`;
  document.body.appendChild(lien);
  lien.click();
  lien.remove();
  URL.revokeObjectURL(url);
}

async function appeler(chemin, options) {
  const reponse = await requete(chemin, options);
  if (reponse.status === 204) return null;
  return reponse.json().catch(() => null);
}

async function requete(chemin, { method = "GET", corps } = {}) {
  const jeton = jetonSession();
  if (!jeton) throw new ErreurCalendrier("NON_AUTHENTIFIE", MESSAGE_SESSION);
  let reponse;
  try {
    reponse = await fetch(`${API_BASE_URL}${chemin}`, {
      method,
      headers: { Authorization: `Bearer ${jeton}`, ...(corps ? { "Content-Type": "application/json" } : {}) },
      body: corps ? JSON.stringify(corps) : undefined,
    });
  } catch {
    throw new ErreurCalendrier("SERVEUR_INJOIGNABLE", MESSAGE_SERVEUR);
  }
  if (reponse.ok) return reponse;
  if (reponse.status === 401) {
    oublierSession();
    throw new ErreurCalendrier("NON_AUTHENTIFIE", MESSAGE_SESSION);
  }
  const contenu = await reponse.json().catch(() => null);
  if (reponse.status >= 500 || !contenu?.code) throw new ErreurCalendrier("SERVEUR_INJOIGNABLE", MESSAGE_SERVEUR);
  throw new ErreurCalendrier(contenu.code, contenu.message);
}
