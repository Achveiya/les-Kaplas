// Base URL du backend Spring Boot. En dev, on la laisse vide : Vite relaie /api vers
// http://localhost:8080 (voir vite.config.js), ce qui évite les erreurs CORS du navigateur.
// Backend : mvn spring-boot:run -Dspring-boot.run.profiles=local (voir docs/modele-donnees-us1.md).
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";

// Jeu de données de secours : sert uniquement si le backend n'est pas lancé (pas de réponse
// ou erreur 5xx), pour que l'écran reste utilisable en démo (Daily, présentation) sans serveur.
// Un bandeau le signale alors à l'écran.
// Reprend le jeu de données de test du backend (DonneesDeTest.java).
const MOCK_PARKINGS = [
  { id: 1, nom: "Parking Gare Centrale", adresse: "1 place de la Gare, Noisy-le-Grand", latitude: 48.8407, longitude: 2.5528, tarifHoraire: 2.4, nbPlaces: 35, nbPlacesLibres: 24, distanceMetres: 180 },
  { id: 2, nom: "Parking Hôtel de Ville", adresse: "12 rue de la Mairie, Noisy-le-Grand", latitude: 48.8487, longitude: 2.5523, tarifHoraire: 1.8, nbPlaces: 16, nbPlacesLibres: 11, distanceMetres: 640 },
  { id: 3, nom: "Parking Cité Descartes", adresse: "2 boulevard Blaise Pascal, Noisy-le-Grand", latitude: 48.8393, longitude: 2.5837, tarifHoraire: 2.0, nbPlaces: 25, nbPlacesLibres: 17, distanceMetres: 2300 },
];

const MOCK_ZONES = {
  1: [
    { id: 1, code: "A", nom: "Niveau 0 - Zone A", niveau: 0, nbPlaces: 20, nbPlacesLibres: 14 },
    { id: 2, code: "B", nom: "Niveau -1 - Zone B", niveau: -1, nbPlaces: 15, nbPlacesLibres: 10 },
  ],
  2: [{ id: 3, code: "A", nom: "Niveau 0 - Zone A", niveau: 0, nbPlaces: 16, nbPlacesLibres: 11 }],
  3: [
    { id: 4, code: "A", nom: "Niveau 0 - Zone A", niveau: 0, nbPlaces: 15, nbPlacesLibres: 10 },
    { id: 5, code: "B", nom: "Niveau -1 - Zone B", niveau: -1, nbPlaces: 10, nbPlacesLibres: 7 },
  ],
};

/**
 * Places d'une zone, générées comme dans DonneesDeTest.creerPlaces : la première PMR, la deuxième
 * électrique, une sur trois occupée, cinq par rangée.
 */
function placesDemo(premierId, code, nombre, hauteurMax) {
  return Array.from({ length: nombre }, (_, index) => {
    const i = index + 1;
    const type = i === 1 ? "PMR" : i === 2 ? "ELECTRIQUE" : "STANDARD";
    return {
      id: premierId + index,
      numero: `${code}${String(i).padStart(2, "0")}`,
      type,
      statut: i % 3 === 0 ? "OCCUPEE" : "LIBRE",
      longueur: 5.0,
      largeur: type === "PMR" ? 3.3 : 2.5,
      hauteurMax,
      positionX: (index % 5) * 30,
      positionY: Math.floor(index / 5) * 60,
    };
  });
}

const MOCK_PLACES = {
  1: placesDemo(1, "A", 20, 2.1),
  2: placesDemo(21, "B", 15, 1.9),
  3: placesDemo(36, "A", 16, null),
  4: placesDemo(52, "A", 15, null),
  5: placesDemo(67, "B", 10, 2.0),
};

// Stationnement de démonstration (celui du jeu de données de test du backend) : il se termine
// 12 minutes après le chargement de la page, pour que l'alerte d'expiration (US4) soit visible.
const MOCK_STATIONNEMENT = {
  id: 1,
  statut: "EN_COURS",
  debut: dateLocaleIso(Date.now() - 48 * 60_000),
  finPrevue: dateLocaleIso(Date.now() + 12 * 60_000),
  place: "A15",
  zone: "A",
  niveau: 0,
  parkingId: 2,
  parking: "Parking Hôtel de Ville",
  tarifHoraire: 1.8,
  immatriculation: "AB-123-CD",
};

/** Date au format renvoyé par le backend : heure locale, sans fuseau (ex. "2026-10-03T18:45:00"). */
function dateLocaleIso(ms) {
  const d = new Date(ms);
  const deux = (n) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${deux(d.getMonth() + 1)}-${deux(d.getDate())}T${deux(d.getHours())}:${deux(d.getMinutes())}:${deux(d.getSeconds())}`;
}

/** Le stationnement de démonstration, avec le statut "expiré" si sa fin prévue est dépassée (comme le backend). */
function stationnementDemo() {
  const expire = MOCK_STATIONNEMENT.statut === "EN_COURS" && new Date(MOCK_STATIONNEMENT.finPrevue) <= new Date();
  return { ...MOCK_STATIONNEMENT, statut: expire ? "EXPIRE" : MOCK_STATIONNEMENT.statut };
}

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

async function getJson(path, options) {
  const res = await fetch(`${API_BASE_URL}${path}`, options);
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
    return secours(err, `/api/zones/${zoneId}/places`, MOCK_PLACES[zoneId] ?? []);
  }
}

/** US4 - GET /api/stationnements/{id} : place, véhicule, début, fin prévue et statut (EN_COURS / EXPIRE / TERMINE). */
export async function fetchStationnement(stationnementId) {
  try {
    return await getJson(`/api/stationnements/${stationnementId}`);
  } catch (err) {
    return secours(err, `/api/stationnements/${stationnementId}`, stationnementDemo());
  }
}

/**
 * US4 / US17 - PATCH /api/stationnements/{id}/prolonger { minutes } : repousse la fin prévue.
 * Le backend répond 409 si le stationnement est expiré ou terminé (l'erreur est alors propagée).
 */
export async function prolongerStationnement(stationnementId, minutes) {
  const path = `/api/stationnements/${stationnementId}/prolonger`;
  try {
    return await getJson(path, {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ minutes }),
    });
  } catch (err) {
    if (err.reponseBackend) throw err;
    // Sans backend, la prolongation n'est gardée que le temps de la session, sur le stationnement de démonstration.
    if (stationnementDemo().statut === "EN_COURS") {
      MOCK_STATIONNEMENT.finPrevue = dateLocaleIso(new Date(MOCK_STATIONNEMENT.finPrevue).getTime() + minutes * 60_000);
    }
    return secours(err, path, stationnementDemo());
  }
}
