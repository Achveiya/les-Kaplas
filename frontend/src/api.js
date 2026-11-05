// Base URL du backend Spring Boot. En dev, on la laisse vide : Vite relaie /api vers
// http://localhost:8080 (voir vite.config.js), ce qui évite les erreurs CORS du navigateur.
// Backend : mvn spring-boot:run -Dspring-boot.run.profiles=local (voir docs/modele-donnees-us1.md).
import { jetonSession, oublierSession, utilisateurSession } from "./session";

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

/** Véhicule de démonstration : celui du jeu de données de test du backend, avec son gabarit en mètres. */
const MOCK_VEHICULE = { immatriculation: "AB-123-CD", type: "VOITURE", longueur: 4.2, largeur: 1.8, hauteur: 1.5 };

/** US3 - La même règle que le serveur (CompatibilitePlace.entre) : la place est-elle adaptée au véhicule ? */
function compatibiliteDemo(place, vehicule) {
  if (place.longueur < vehicule.longueur) return "TROP_COURTE";
  if (place.largeur < vehicule.largeur) return "TROP_ETROITE";
  if (place.hauteurMax != null && place.hauteurMax < vehicule.hauteur) return "TROP_BASSE";
  return "ADAPTEE";
}

/**
 * Places d'une zone, générées comme dans DonneesDeTest.creerPlaces : la première PMR, la deuxième
 * électrique, la cinquième pour les motos, une sur trois occupée, cinq par rangée.
 */
function placesDemo(premierId, code, nombre, hauteurMax) {
  return Array.from({ length: nombre }, (_, index) => {
    const i = index + 1;
    const type = i === 1 ? "PMR" : i === 2 ? "ELECTRIQUE" : i === 5 ? "MOTO" : "STANDARD";
    const place = {
      id: premierId + index,
      numero: `${code}${String(i).padStart(2, "0")}`,
      type,
      statut: i % 3 === 0 ? "OCCUPEE" : "LIBRE",
      longueur: type === "MOTO" ? 2.2 : 5.0,
      largeur: type === "PMR" ? 3.3 : type === "MOTO" ? 1.2 : 2.5,
      hauteurMax,
      positionX: (index % 5) * 30,
      positionY: Math.floor(index / 5) * 60,
    };
    return { ...place, compatibilite: compatibiliteDemo(place, MOCK_VEHICULE) };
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
  adresse: "12 rue de la Mairie, Noisy-le-Grand",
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
export async function fetchPlaces(zoneId, statut, gabarit) {
  const parametres = new URLSearchParams();
  if (statut) parametres.set("statut", statut);
  // Gabarit choisi par le conducteur (gabarit.js) : chaque place lui est comparée.
  if (gabarit) parametres.set("gabarit", gabarit.code);
  const query = parametres.toString() ? `?${parametres}` : "";
  try {
    return await getJson(`/api/zones/${zoneId}/places${query}`);
  } catch (err) {
    const places = MOCK_PLACES[zoneId] ?? [];
    return secours(err, `/api/zones/${zoneId}/places`, gabarit ? places.map((p) => ({ ...p, compatibilite: compatibiliteDemo(p, gabarit) })) : places);
  }
}

/**
 * US3 - GET /api/vehicule : le véhicule du conducteur et son gabarit (longueur, largeur, hauteur en mètres),
 * auquel le serveur compare chaque place ("compatibilite" des places). Null si aucun véhicule n'est connu.
 */
export async function fetchVehicule() {
  try {
    return await getJson("/api/vehicule");
  } catch (err) {
    if (err.reponseBackend) return null;
    return secours(err, "/api/vehicule", MOCK_VEHICULE);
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

// ---------------------------------------------------------------------------------------------
// US2 / US17 - Paiement du stationnement et de sa prolongation. Le paiement est simulé : aucun
// prestataire, aucun débit réel.
// ---------------------------------------------------------------------------------------------

/** Cartes de test du paiement simulé (les mêmes que SimulateurPaiement.java) et ce que chacune déclenche. */
export const CARTES_DE_TEST = [
  { numero: "4242 4242 4242 4242", effet: "Paiement accepté" },
  { numero: "4000 0000 0000 0002", effet: "Carte refusée par la banque" },
  { numero: "4000 0000 0000 0119", effet: "Erreur technique" },
];

/**
 * Échec d'un paiement. `type` : "REFUSE" (moyen de paiement refusé, `message` donne le motif),
 * "ERREUR_TECHNIQUE", "PLACE_PRISE", "STATIONNEMENT_TERMINE" (prolongation trop tardive) ou "INVALIDE".
 * Ne contient jamais le numéro de carte.
 */
export class ErreurPaiement extends Error {
  constructor(type, message) {
    super(message);
    this.type = type;
  }
}

/** US2 - GET /api/places/{id} : une place avec sa zone, son parking et le tarif horaire. */
export async function fetchPlace(placeId) {
  try {
    return await getJson(`/api/places/${placeId}`);
  } catch (err) {
    const place = placeDemo(placeId);
    if (!place && !err.reponseBackend) throw new Error(`Place de démonstration inconnue : ${placeId}`);
    return secours(err, `/api/places/${placeId}`, place);
  }
}

/**
 * US2 / US17 - POST /api/paiements : paie et démarre un stationnement ({ placeId, ... }), ou paie la
 * prolongation d'un stationnement en cours ({ stationnementId, ... }). Le montant est calculé par le serveur.
 * Renvoie le paiement accepté, ou lève une ErreurPaiement (402 refusé, 503 erreur technique,
 * 409 place déjà prise ou stationnement terminé, 401 session expirée).
 * US16 : si le conducteur est connecté, son jeton est joint et le paiement est rattaché à son compte ;
 * sinon c'est un paiement sans compte.
 */
export async function payerStationnement({ placeId, stationnementId, dureeMinutes, moyen, numeroCarte }) {
  const demande = { placeId, stationnementId, dureeMinutes, moyen, numeroCarte };
  const jeton = jetonSession();
  let reponse;
  try {
    reponse = await fetch(`${API_BASE_URL}/api/paiements`, {
      method: "POST",
      headers: { "Content-Type": "application/json", ...(jeton ? { Authorization: `Bearer ${jeton}` } : {}) },
      body: JSON.stringify(demande),
    });
  } catch {
    return payerEnDemo(demande);
  }
  const corps = await reponse.json().catch(() => null);
  if (reponse.status === 201) {
    signalerModeDemo(false);
    return corps;
  }
  if (reponse.status === 401) {
    // Le serveur ne reconnaît plus la session : elle est fermée ici aussi, et rien n'a été payé.
    oublierSession();
    throw new ErreurPaiement("SESSION_EXPIREE", "Votre session a expiré.");
  }
  if (reponse.status === 402) throw new ErreurPaiement("REFUSE", corps?.message ?? "Le moyen de paiement a été refusé.");
  if (reponse.status === 503 && corps?.code === "ERREUR_TECHNIQUE") throw new ErreurPaiement("ERREUR_TECHNIQUE", corps.message);
  if (reponse.status === 409) {
    throw stationnementId != null
      ? new ErreurPaiement("STATIONNEMENT_TERMINE", "Ce stationnement est terminé.")
      : new ErreurPaiement("PLACE_PRISE", "Cette place vient d'être prise.");
  }
  // Autre erreur 5xx : le backend est arrêté (c'est le relais de Vite qui répond), comme pour les autres appels.
  if (reponse.status >= 500) return payerEnDemo(demande);
  throw new ErreurPaiement("INVALIDE", "La demande de paiement n'est pas valide.");
}

/** US2 - GET /api/paiements/{id} : le reçu d'un paiement (montant, référence, stationnement payé). */
export async function fetchPaiement(paiementId) {
  try {
    return await getJson(`/api/paiements/${paiementId}`);
  } catch (err) {
    const paiement = PAIEMENTS_DEMO.get(String(paiementId));
    if (!paiement && !err.reponseBackend) throw new Error(`Paiement de démonstration inconnu : ${paiementId}`);
    return secours(err, `/api/paiements/${paiementId}`, paiement);
  }
}

/** Comme le serveur : { payeur: "Camille M." } pour un conducteur connecté, rien pour un paiement sans compte. */
function nomPayeurDemo() {
  const utilisateur = utilisateurSession();
  if (!utilisateur) return {};
  return { payeur: utilisateur.nom ? `${utilisateur.prenom} ${utilisateur.nom[0]}.` : utilisateur.prenom };
}

/** Paiements acceptés sans backend : gardés en mémoire le temps de la session, pour afficher le reçu. */
const PAIEMENTS_DEMO = new Map();

function placeDemo(placeId) {
  for (const [parkingId, zones] of Object.entries(MOCK_ZONES)) {
    for (const zone of zones) {
      const place = (MOCK_PLACES[zone.id] ?? []).find((p) => String(p.id) === String(placeId));
      if (!place) continue;
      const parking = MOCK_PARKINGS.find((pk) => String(pk.id) === parkingId);
      return {
        id: place.id,
        numero: place.numero,
        type: place.type,
        statut: place.statut,
        zone: zone.code,
        niveau: zone.niveau,
        parkingId: parking.id,
        parking: parking.nom,
        adresse: parking.adresse,
        tarifHoraire: parking.tarifHoraire,
      };
    }
  }
  return null;
}

/** Sans backend, le paiement suit les mêmes règles que le simulateur du serveur, sur les données de démonstration. */
function payerEnDemo({ placeId, stationnementId, dureeMinutes, moyen, numeroCarte }) {
  const prolongation = stationnementId != null;
  const place = prolongation ? null : placeDemo(placeId);
  if (prolongation && stationnementDemo().statut !== "EN_COURS") {
    throw new ErreurPaiement("STATIONNEMENT_TERMINE", "Ce stationnement est terminé.");
  }
  if (!prolongation && !place) throw new ErreurPaiement("INVALIDE", "La demande de paiement n'est pas valide.");
  if (!prolongation && place.statut !== "LIBRE") throw new ErreurPaiement("PLACE_PRISE", "Cette place vient d'être prise.");
  if (moyen === "CB") {
    const chiffres = (numeroCarte ?? "").replace(/[\s-]/g, "");
    const [acceptee, refusee, erreurTechnique] = CARTES_DE_TEST.map((carte) => carte.numero.replace(/\s/g, ""));
    if (chiffres === "") throw new ErreurPaiement("REFUSE", "Le numéro de carte est manquant.");
    if (!/^\d{13,19}$/.test(chiffres)) throw new ErreurPaiement("REFUSE", "Le numéro de carte n'est pas valide.");
    if (chiffres === refusee) throw new ErreurPaiement("REFUSE", "La carte a été refusée par la banque.");
    if (chiffres === erreurTechnique) {
      throw new ErreurPaiement("ERREUR_TECHNIQUE", "Le service de paiement est momentanément indisponible. Aucun montant n'a été débité.");
    }
    if (chiffres !== acceptee) {
      throw new ErreurPaiement("REFUSE", "Cette carte n'est pas reconnue : seul un moyen de paiement de test est accepté.");
    }
  }

  signalerModeDemo(true);
  const maintenant = Date.now();
  let periodeDebut;
  if (prolongation) {
    // La fin du stationnement de démonstration est repoussée de la durée payée.
    periodeDebut = MOCK_STATIONNEMENT.finPrevue;
    MOCK_STATIONNEMENT.finPrevue = dateLocaleIso(new Date(periodeDebut).getTime() + dureeMinutes * 60_000);
  } else {
    // La place devient occupée et le stationnement de démonstration devient celui qui vient d'être payé.
    Object.values(MOCK_PLACES).flat().find((p) => p.id === place.id).statut = "OCCUPEE";
    periodeDebut = dateLocaleIso(maintenant);
    Object.assign(MOCK_STATIONNEMENT, {
      statut: "EN_COURS",
      debut: periodeDebut,
      finPrevue: dateLocaleIso(maintenant + dureeMinutes * 60_000),
      place: place.numero,
      zone: place.zone,
      niveau: place.niveau,
      parkingId: place.parkingId,
      parking: place.parking,
      adresse: place.adresse,
      tarifHoraire: place.tarifHoraire,
    });
  }
  const paiement = {
    id: PAIEMENTS_DEMO.size + 1,
    type: prolongation ? "PROLONGATION" : "INITIAL",
    statut: "VALIDE",
    montant: Math.round((MOCK_STATIONNEMENT.tarifHoraire * dureeMinutes * 100) / 60) / 100,
    moyen,
    datePaiement: dateLocaleIso(maintenant),
    referenceTransaction: `DEMO-${String(maintenant).slice(-8)}`,
    stationnementId: MOCK_STATIONNEMENT.id,
    periodeDebut,
    periodeFin: MOCK_STATIONNEMENT.finPrevue,
    finPrevue: MOCK_STATIONNEMENT.finPrevue,
    place: MOCK_STATIONNEMENT.place,
    zone: MOCK_STATIONNEMENT.zone,
    niveau: MOCK_STATIONNEMENT.niveau,
    parkingId: MOCK_STATIONNEMENT.parkingId,
    parking: MOCK_STATIONNEMENT.parking,
    adresse: MOCK_STATIONNEMENT.adresse,
    tarifHoraire: MOCK_STATIONNEMENT.tarifHoraire,
    immatriculation: MOCK_STATIONNEMENT.immatriculation,
    ...nomPayeurDemo(),
  };
  PAIEMENTS_DEMO.set(String(paiement.id), paiement);
  return paiement;
}
