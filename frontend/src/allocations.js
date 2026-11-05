// SCRUM-26 - Allocation des places aux employés, par le gestionnaire (SCRUM-64 : interface, SCRUM-65 : API).
// Les appels portent le jeton de la session du gestionnaire. Contrairement à api.js, aucune donnée de secours :
// quand le serveur ne répond pas, l'erreur est affichée, pour ne jamais allouer une place qui n'existe pas.
import { jetonSession, oublierSession } from "./session";

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";

/** Rôle autorisé à allouer des places (le même que côté serveur, AllocationController). */
const ROLE_GESTIONNAIRE = "GESTIONNAIRE";

export function peutAllouer(utilisateur) {
  return utilisateur?.role === ROLE_GESTIONNAIRE;
}

/**
 * Erreur d'un appel d'allocation : `code` stable ("PLACE_DEJA_ALLOUEE", "PERIODE_INVALIDE", "NON_AUTHENTIFIE",
 * "ACCES_REFUSE", "SERVEUR_INJOIGNABLE"...), `message` à afficher et `statut` HTTP (0 sans réponse du serveur).
 */
export class ErreurAllocation extends Error {
  constructor(code, message, statut = 0) {
    super(message);
    this.code = code;
    this.statut = statut;
  }
}

/** Libellés des statuts d'une allocation (StatutAllocation côté serveur). */
export const STATUTS_ALLOCATION = {
  A_VENIR: "À venir",
  EN_COURS: "En cours",
  TERMINEE: "Terminée",
  REVOQUEE: "Révoquée",
};

/** Libellés des types et des statuts d'une place (TypePlace et StatutPlace côté serveur). */
export const TYPES_PLACE = { STANDARD: "Standard", PMR: "PMR", ELECTRIQUE: "Électrique", MOTO: "Moto" };
export const STATUTS_PLACE = { LIBRE: "libre", OCCUPEE: "occupée", RESERVEE: "réservée", HORS_SERVICE: "hors service" };

/**
 * GET /api/allocations/employes : les employés à qui une place peut être allouée (agents et gestionnaires),
 * par ordre alphabétique. [{ id, prenom, nom, email, role }]
 */
export function fetchEmployes() {
  return appeler("/api/allocations/employes");
}

/**
 * GET /api/allocations : les allocations, de la plus récente à la plus ancienne ; limitées à un parking si
 * `parkingId` est donné. [{ id, statut, debut, fin, creeLe, revoqueeLe, notifieeLe, placeId, place, zone, niveau,
 * parkingId, parking, employeId, employe, employeEmail, attribuePar }]
 */
export function fetchAllocations({ parkingId } = {}) {
  return appeler("/api/allocations", { parametres: { parkingId } });
}

/**
 * POST /api/allocations : alloue la place à l'employé pour la période, et prévient l'employé. `debut` et `fin` :
 * "AAAA-MM-JJTHH:MM" (heure locale). Renvoie l'allocation ; `notifieeLe` est vide si la notification a échoué.
 * Lève une ErreurAllocation : PLACE_DEJA_ALLOUEE (409), PLACE_HORS_SERVICE (409), PERIODE_INVALIDE (400),
 * COMPTE_NON_EMPLOYE (400), PLACE_INCONNUE ou EMPLOYE_INCONNU (404).
 */
export function allouerPlace({ placeId, employeId, debut, fin }) {
  return appeler("/api/allocations", { methode: "POST", corps: { placeId, employeId, debut, fin } });
}

/**
 * DELETE /api/allocations/{id} : révoque une allocation à venir ou en cours et prévient l'employé. Renvoie
 * l'allocation révoquée ; ErreurAllocation ALLOCATION_CLOTUREE (409) si elle est déjà révoquée ou terminée.
 */
export function revoquerAllocation(allocationId) {
  return appeler(`/api/allocations/${allocationId}`, { methode: "DELETE" });
}

/** GET /api/parkings : les parkings du formulaire. [{ id, nom, adresse, nbPlaces, nbPlacesLibres... }] */
export function fetchParkingsAllocation() {
  return appeler("/api/parkings");
}

/** GET /api/parkings/{id}/zones : les zones d'un parking. [{ id, code, nom, niveau, nbPlaces, nbPlacesLibres }] */
export function fetchZonesAllocation(parkingId) {
  return appeler(`/api/parkings/${parkingId}/zones`);
}

/** GET /api/zones/{id}/places : toutes les places d'une zone, quel que soit leur statut. [{ id, numero, type, statut }] */
export function fetchPlacesAllocation(zoneId) {
  return appeler(`/api/zones/${zoneId}/places`);
}

async function appeler(chemin, { methode = "GET", corps, parametres = {} } = {}) {
  const requete = new URLSearchParams();
  Object.entries(parametres).forEach(([cle, valeur]) => {
    if (valeur !== undefined && valeur !== null && valeur !== "") requete.set(cle, valeur);
  });
  const jeton = jetonSession();
  const enTetes = jeton ? { Authorization: `Bearer ${jeton}` } : {};
  if (corps !== undefined) enTetes["Content-Type"] = "application/json";
  let reponse;
  try {
    reponse = await fetch(`${API_BASE_URL}${chemin}${requete.toString() ? `?${requete}` : ""}`, {
      method: methode,
      headers: enTetes,
      body: corps === undefined ? undefined : JSON.stringify(corps),
    });
  } catch {
    throw new ErreurAllocation("SERVEUR_INJOIGNABLE", "Le serveur est injoignable : réessayez dans un instant.");
  }
  const contenu = await reponse.json().catch(() => null);
  if (reponse.ok && contenu !== null) return contenu;
  if (reponse.status === 401) {
    oublierSession();
    throw new ErreurAllocation("NON_AUTHENTIFIE", "Votre session a expiré : reconnectez-vous.", 401);
  }
  if (reponse.status === 403) {
    // Le message du serveur parle de l'écran des agents : celui-ci est réservé aux gestionnaires.
    throw new ErreurAllocation("ACCES_REFUSE", "Cet écran est réservé aux gestionnaires.", 403);
  }
  if (reponse.status >= 500 || !contenu?.code) {
    throw new ErreurAllocation("SERVEUR_INJOIGNABLE", "Le serveur est injoignable : réessayez dans un instant.", reponse.status);
  }
  throw new ErreurAllocation(contenu.code, contenu.message, reponse.status);
}
