// Jira US13 - Tableau de bord analytique du gestionnaire : occupation, pics d'affluence et infractions sur une période.
// Les appels portent le jeton de la session du gestionnaire. Comme pour l'allocation, aucune donnée de secours :
// quand le serveur ne répond pas, l'erreur est affichée plutôt que des chiffres inventés.
import { jetonSession, oublierSession } from "./session";

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";

/** Rôle autorisé à consulter le tableau de bord analytique (le même que côté serveur, StatistiquesController). */
const ROLE_GESTIONNAIRE = "GESTIONNAIRE";

export function peutConsulterStatistiques(utilisateur) {
  return utilisateur?.role === ROLE_GESTIONNAIRE;
}

/**
 * Erreur d'un appel : `code` stable ("PERIODE_INVALIDE", "PARKING_INCONNU", "NON_AUTHENTIFIE", "ACCES_REFUSE",
 * "SERVEUR_INJOIGNABLE"), `message` à afficher et `statut` HTTP (0 sans réponse du serveur).
 */
export class ErreurStatistiques extends Error {
  constructor(code, message, statut = 0) {
    super(message);
    this.code = code;
    this.statut = statut;
  }
}

/**
 * GET /api/statistiques/tableau-de-bord?du=&au=&parkingId= : le tableau de bord de la période (jours AAAA-MM-JJ
 * inclus ; sans dates, les 7 derniers jours), pour un parking ou pour tous.
 * { periode: { du, au, jours, debut, fin }, parking: { id, nom } | null,
 *   indicateurs: { places, tauxOccupationMoyen, pic: { debut, fin, tauxOccupation, placesOccupees } | null,
 *                  heureDePointe, tauxOccupationHeureDePointe, stationnements, dureeMoyenneMinutes,
 *                  infractions, tauxInfractions },
 *   parJour: [{ date, tauxOccupation, stationnements, infractions }],
 *   profilHoraire: [{ heure, tauxOccupation }] (24), profilHebdomadaire: [{ jour, libelle, tauxOccupation }] (7),
 *   parZone: [{ zoneId, code, nom, parkingId, parking, places, tauxOccupation, infractions }],
 *   parMotif: [{ motif, nombre }], genereLe }
 * Les taux sont en pourcentage (0 à 100, à 0,1 près), ou null quand ils ne se calculent pas.
 */
export function fetchTableauDeBordAnalytique({ du, au, parkingId } = {}) {
  return appeler("/api/statistiques/tableau-de-bord", { du, au, parkingId });
}

/** GET /api/parkings : les parkings du filtre. [{ id, nom, ... }] */
export function fetchParkingsStatistiques() {
  return appeler("/api/parkings");
}

async function appeler(chemin, parametres = {}) {
  const requete = new URLSearchParams();
  Object.entries(parametres).forEach(([cle, valeur]) => {
    if (valeur !== undefined && valeur !== null && valeur !== "") requete.set(cle, valeur);
  });
  const jeton = jetonSession();
  let reponse;
  try {
    reponse = await fetch(`${API_BASE_URL}${chemin}${requete.toString() ? `?${requete}` : ""}`, {
      headers: jeton ? { Authorization: `Bearer ${jeton}` } : {},
    });
  } catch {
    throw new ErreurStatistiques("SERVEUR_INJOIGNABLE", "Le serveur est injoignable : réessayez dans un instant.");
  }
  const contenu = await reponse.json().catch(() => null);
  if (reponse.ok && contenu !== null) return contenu;
  if (reponse.status === 401) {
    oublierSession();
    throw new ErreurStatistiques("NON_AUTHENTIFIE", "Votre session a expiré : reconnectez-vous.", 401);
  }
  if (reponse.status === 403) {
    // Le message du serveur parle de l'écran des agents : celui-ci est réservé aux gestionnaires.
    throw new ErreurStatistiques("ACCES_REFUSE", "Cet écran est réservé aux gestionnaires.", 403);
  }
  if (reponse.status >= 500 || !contenu?.code) {
    throw new ErreurStatistiques("SERVEUR_INJOIGNABLE", "Le serveur est injoignable : réessayez dans un instant.", reponse.status);
  }
  throw new ErreurStatistiques(contenu.code, contenu.message, reponse.status);
}
