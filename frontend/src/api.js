// Base URL du backend Spring Boot. En dev, on la laisse vide : Vite relaie /api vers
// http://localhost:8080 (voir vite.config.js), ce qui évite les erreurs CORS du navigateur.
// Backend : mvn spring-boot:run -Dspring-boot.run.profiles=local (voir docs/modele-donnees-us1.md).
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";

// Jeu de données de secours : sert uniquement si le backend n'est pas lancé (pas de réponse
// ou erreur 5xx), pour que l'écran reste utilisable en démo (Daily, présentation) sans serveur.
// Un bandeau le signale alors à l'écran.
// Reprend le jeu de données de test du backend (DonneesDeTest.java).
const MOCK_PARKINGS = [
  { id: 1, nom: "Parking Gare Centrale", adresse: "1 place de la Gare, Noisy-le-Grand", latitude: 48.8407, longitude: 2.5528, tarifHoraire: 2.4, nbPlaces: 18, nbPlacesLibres: 13, distanceMetres: 180 },
  { id: 2, nom: "Parking Hôtel de Ville", adresse: "12 rue de la Mairie, Noisy-le-Grand", latitude: 48.8487, longitude: 2.5523, tarifHoraire: 1.8, nbPlaces: 6, nbPlacesLibres: 4, distanceMetres: 640 },
  { id: 3, nom: "Parking Cité Descartes", adresse: "2 boulevard Blaise Pascal, Noisy-le-Grand", latitude: 48.8393, longitude: 2.5837, tarifHoraire: 2.0, nbPlaces: 14, nbPlacesLibres: 10, distanceMetres: 2300 },
];

const MOCK_ZONES = {
  1: [
    { id: 1, code: "A", nom: "Niveau 0 - Zone A", niveau: 0, nbPlaces: 10, nbPlacesLibres: 7 },
    { id: 2, code: "B", nom: "Niveau -1 - Zone B", niveau: -1, nbPlaces: 8, nbPlacesLibres: 6 },
  ],
  2: [{ id: 3, code: "A", nom: "Niveau 0 - Zone A", niveau: 0, nbPlaces: 6, nbPlacesLibres: 4 }],
  3: [
    { id: 4, code: "A", nom: "Niveau 0 - Zone A", niveau: 0, nbPlaces: 7, nbPlacesLibres: 5 },
    { id: 5, code: "B", nom: "Niveau -1 - Zone B", niveau: -1, nbPlaces: 7, nbPlacesLibres: 5 },
  ],
};

const MOCK_PLACES = {
  1: [
    { id: 1, numero: "A01", type: "PMR", statut: "OCCUPEE", longueur: 5.0, largeur: 3.3, hauteurMax: 2.1, positionX: 0, positionY: 0 },
    { id: 2, numero: "A02", type: "ELECTRIQUE", statut: "LIBRE", longueur: 5.0, largeur: 2.5, hauteurMax: 2.1, positionX: 30, positionY: 0 },
    { id: 3, numero: "A03", type: "STANDARD", statut: "LIBRE", longueur: 5.0, largeur: 2.5, hauteurMax: 2.1, positionX: 60, positionY: 0 },
    { id: 4, numero: "A04", type: "STANDARD", statut: "LIBRE", longueur: 5.0, largeur: 2.5, hauteurMax: 2.1, positionX: 90, positionY: 0 },
    { id: 5, numero: "A05", type: "STANDARD", statut: "OCCUPEE", longueur: 5.0, largeur: 2.5, hauteurMax: 2.1, positionX: 120, positionY: 0 },
    { id: 6, numero: "A06", type: "STANDARD", statut: "LIBRE", longueur: 5.0, largeur: 2.5, hauteurMax: 2.1, positionX: 0, positionY: 60 },
    { id: 7, numero: "A07", type: "STANDARD", statut: "LIBRE", longueur: 5.0, largeur: 2.5, hauteurMax: 2.1, positionX: 30, positionY: 60 },
    { id: 8, numero: "A08", type: "STANDARD", statut: "OCCUPEE", longueur: 5.0, largeur: 2.5, hauteurMax: 2.1, positionX: 60, positionY: 60 },
    { id: 9, numero: "A09", type: "STANDARD", statut: "LIBRE", longueur: 5.0, largeur: 2.5, hauteurMax: 2.1, positionX: 90, positionY: 60 },
    { id: 10, numero: "A10", type: "STANDARD", statut: "LIBRE", longueur: 5.0, largeur: 2.5, hauteurMax: 2.1, positionX: 120, positionY: 60 },
  ],
};

// Mode démo : vrai quand la dernière réponse vient des données de secours (backend injoignable).
// Les écrans l'affichent avec <BandeauDemo /> (src/components/BandeauDemo.jsx).
let modeDemo = false;
const abonnesModeDemo = new Set();

function signalerModeDemo(actif) {
  if (modeDemo === actif) return;
  modeDemo = actif;
  abonnesModeDemo.forEach((abonne) => abonne());
}

export function estEnModeDemo() {
  return modeDemo;
}

/** S'abonne aux changements du mode démo ; renvoie la fonction de désabonnement. */
export function abonnerModeDemo(abonne) {
  abonnesModeDemo.add(abonne);
  return () => abonnesModeDemo.delete(abonne);
}

async function getJson(path) {
  const res = await fetch(`${API_BASE_URL}${path}`);
  if (res.status >= 400 && res.status < 500) {
    // Le backend a répondu (ex. 404 parking inconnu) : c'est une vraie erreur, pas une panne.
    const erreur = new Error(`Erreur API ${res.status} sur ${path}`);
    erreur.reponseBackend = true;
    throw erreur;
  }
  if (!res.ok) {
    throw new Error(`Erreur API ${res.status} sur ${path}`);
  }
  signalerModeDemo(false);
  return res.json();
}

/** Backend injoignable : bascule sur les données de démonstration et active le bandeau. */
function secours(err, path, donnees) {
  if (err.reponseBackend) throw err;
  console.warn(`API ${path} indisponible, utilisation des données de démonstration.`, err);
  signalerModeDemo(true);
  return donnees;
}

/**
 * US1 - GET /api/parkings?lat=&lon=&type= : parkings avec leur nombre de places libres.
 * Avec `type` (PMR, ELECTRIQUE...), seules les places de ce type sont comptées.
 */
export async function fetchParkings({ lat, lon, type } = {}) {
  try {
    const params = new URLSearchParams();
    if (lat != null) params.set("lat", lat);
    if (lon != null) params.set("lon", lon);
    if (type) params.set("type", type);
    const query = params.toString() ? `?${params.toString()}` : "";
    return await getJson(`/api/parkings${query}`);
  } catch (err) {
    return secours(err, "/api/parkings", MOCK_PARKINGS);
  }
}

/** GET /api/parkings/{id} : un parking (nom, adresse, tarif horaire, places libres). */
export async function fetchParking(parkingId) {
  try {
    return await getJson(`/api/parkings/${parkingId}`);
  } catch (err) {
    return secours(err, `/api/parkings/${parkingId}`,
      MOCK_PARKINGS.find((pk) => String(pk.id) === String(parkingId)) ?? MOCK_PARKINGS[0]);
  }
}

/** GET /api/parkings/{id}/zones : zones d'un parking avec leurs places libres. */
export async function fetchZones(parkingId) {
  try {
    return await getJson(`/api/parkings/${parkingId}/zones`);
  } catch (err) {
    return secours(err, `/api/parkings/${parkingId}/zones`, MOCK_ZONES[parkingId] ?? []);
  }
}

/** US1 - GET /api/zones/{id}/places?statut= : places d'une zone (libres et occupées). */
export async function fetchPlaces(zoneId, statut) {
  try {
    const query = statut ? `?statut=${statut}` : "";
    return await getJson(`/api/zones/${zoneId}/places${query}`);
  } catch (err) {
    return secours(err, `/api/zones/${zoneId}/places`, MOCK_PLACES[zoneId] ?? MOCK_PLACES[1]);
  }
}
