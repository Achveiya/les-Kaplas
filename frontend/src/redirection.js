// Où aller après la connexion ou « Continuer sans compte ».
//
// L'écran de connexion mémorise la page d'où l'on venait (ex. /agent si une session agent vient d'expirer). On n'y
// retourne que si le rôle qui arrive y a droit ; sinon on va sur l'accueil de ce rôle. Sans cette règle, un invité
// renvoyé vers /agent repartait aussitôt sur la connexion (la page semblait ne rien faire), et un conducteur qui se
// connectait après un agent tombait sur « Écran réservé aux agents ».
//
// Module sans React, testé par `npm test` (node --test).

/** Écrans réservés au gestionnaire. */
const PAGES_GESTIONNAIRE = ["/gestionnaire", "/allocations"];
/** Écrans réservés aux agents et aux gestionnaires. */
const PAGES_AGENT = ["/agent", "/controle-verification", "/controle-resultat", "/controle-historique", "/verbalisation"];
/** Écrans qui demandent un compte conducteur (la carte, le plan et le paiement restent ouverts aux invités). */
const PAGES_CONDUCTEUR = ["/mon-compte", "/reservation"];

function commencePar(chemin, prefixes) {
  const sansParametres = chemin.split(/[?#]/)[0];
  return prefixes.some((p) => sansParametres === p || sansParametres.startsWith(`${p}/`) || sansParametres.startsWith(`${p}-`));
}

/** L'accueil de chaque rôle ; « / » mène lui-même à la carte (conducteur, invité), /agent ou l'occupation. */
export function accueilDuRole(utilisateur) {
  if (utilisateur?.role === "GESTIONNAIRE") return "/gestionnaire/occupation";
  if (utilisateur?.role === "AGENT") return "/agent";
  return "/";
}

/**
 * La page où aller : `retour` si `utilisateur` (null pour un invité) a le droit de l'ouvrir, sinon l'accueil de son
 * rôle. Une adresse qui ne commence pas par un seul « / » (lien vers un autre site) n'est jamais suivie.
 */
export function destinationApresConnexion(retour, utilisateur) {
  const accueil = accueilDuRole(utilisateur);
  if (typeof retour !== "string" || !retour.startsWith("/") || retour.startsWith("//") || retour === "/connexion") {
    return accueil;
  }
  const role = utilisateur?.role ?? null;
  if (commencePar(retour, PAGES_GESTIONNAIRE)) return role === "GESTIONNAIRE" ? retour : accueil;
  if (commencePar(retour, PAGES_AGENT)) return role === "AGENT" || role === "GESTIONNAIRE" ? retour : accueil;
  if (commencePar(retour, PAGES_CONDUCTEUR)) return role === "CONDUCTEUR" ? retour : accueil;
  return retour;
}
