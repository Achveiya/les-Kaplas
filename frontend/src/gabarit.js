// Gabarit du véhicule, choisi avant de chercher une place (comme sur Zenpark) : le conducteur reconnaît son modèle,
// il n'a pas à connaître ses dimensions. Le plan des places compare chaque place à ce gabarit
// (GET /api/zones/{id}/places?gabarit=MOYEN). Mêmes valeurs que GabaritVehicule côté serveur.
// Le choix est retenu dans ce navigateur (confort seulement : sans stockage, « Moyen » est proposé).
import { useSyncExternalStore } from "react";

export const GABARITS = [
  { code: "PETIT", libelle: "Petit", exemples: ["Polo", "Twingo", "Yaris"], longueur: 4.1, largeur: 1.75, hauteur: 1.55 },
  { code: "MOYEN", libelle: "Moyen", exemples: ["Clio", "208", "Golf"], longueur: 4.3, largeur: 1.8, hauteur: 1.55 },
  { code: "GRAND", libelle: "Grand", exemples: ["3008", "5008", "Model 3"], longueur: 4.75, largeur: 1.9, hauteur: 1.7 },
  { code: "TRES_GRAND", libelle: "Très grand", exemples: ["Model Y", "Cayenne", "X5"], longueur: 4.95, largeur: 2.0, hauteur: 1.8 },
  { code: "TRES_HAUT", libelle: "Très haut (≥ 2 m)", exemples: ["Trafic", "Transit", "Master"], longueur: 4.99, largeur: 2.0, hauteur: 2.5 },
  { code: "MOTO", libelle: "Moto", exemples: ["Moto", "Scooter"], longueur: 2.2, largeur: 0.9, hauteur: 1.4 },
];

const CLE = "parkandsee.gabarit";
const PAR_DEFAUT = "MOYEN";
const abonnes = new Set();

function lire() {
  try {
    const code = localStorage.getItem(CLE);
    return GABARITS.some((g) => g.code === code) ? code : PAR_DEFAUT;
  } catch {
    return memoire;
  }
}
let memoire = PAR_DEFAUT;

export function choisirGabarit(code) {
  memoire = code;
  try {
    localStorage.setItem(CLE, code);
  } catch {
    // Stockage indisponible : le choix vaut pour cet onglet.
  }
  abonnes.forEach((abonne) => abonne());
}

export function gabaritDe(code) {
  return GABARITS.find((g) => g.code === code) ?? GABARITS.find((g) => g.code === PAR_DEFAUT);
}

/** Le gabarit choisi ; le composant se met à jour quand il change. */
export function useGabarit() {
  const code = useSyncExternalStore(
    (abonne) => {
      abonnes.add(abonne);
      return () => abonnes.delete(abonne);
    },
    lire
  );
  return gabaritDe(code);
}
