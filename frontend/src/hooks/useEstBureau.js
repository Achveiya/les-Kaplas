import { useSyncExternalStore } from "react";

/** Largeur à partir de laquelle les écrans passent en mise en page "ordinateur" (sinon : téléphone / tablette). */
export const LARGEUR_BUREAU = 900;

const requete = `(min-width: ${LARGEUR_BUREAU}px)`;

function abonner(rappel) {
  const media = window.matchMedia(requete);
  media.addEventListener("change", rappel);
  return () => media.removeEventListener("change", rappel);
}

/** Vrai sur un écran d'ordinateur ; se met à jour quand la fenêtre est redimensionnée. */
export default function useEstBureau() {
  return useSyncExternalStore(abonner, () => window.matchMedia(requete).matches);
}
