import { APP, API, COMPTES, jeton, pause } from "../lib.js";

/** La place A04 du parking Gare Centrale : libre dans les données de démo. */
async function cliquerPlace(partie, numero) {
  await partie.cliquer(partie.page.locator(`button[aria-label^="Place ${numero},"]`));
}

async function reserverPlusTard(partie, numero, arrivee) {
  const { page } = partie;
  await cliquerPlace(partie, numero);
  const fiche = page.locator(".choix-fiche-action");
  await partie.cliquer(fiche.getByRole("radio", { name: "Plus tard" }));
  await partie.cliquer(fiche.getByRole("link", { name: "Réserver", exact: true }), { attendre: 1200 });
  await partie.cliquer(page.locator("label").filter({ hasText: arrivee }).first());
  await partie.cliquer(page.getByRole("button", { name: /^Continuer/ }), { attendre: 1000 });
}

export default async function conducteur(partie) {
  const { page } = partie;
  await partie.carton("Le conducteur", "Trouver une place adaptée, la payer d'avance, arriver sans repayer.");

  await partie.connecter(COMPTES.conductrice);
  await page.goto(`${APP}/`);
  await page.waitForSelector(".gab-puce");
  await partie.legende("Camille cherche une place près de la gare.", 4000);

  // Gabarit du véhicule
  await partie.cliquer(page.locator(".gab-puce").first());
  await partie.legende("Elle indique le gabarit de son véhicule, comme sur les applis du marché.", 1500);
  await partie.cliquer(page.locator(".gab-grille button").filter({ hasText: "Très haut" }));
  await pause(1500);

  // Plan de Gare Centrale
  await partie.cliquer(page.locator(":visible", { hasText: /^Parking Gare Centrale$/ }).last());
  await partie.cliquer(page.locator(":is(a,button):visible", { hasText: /^Choisir$/ }).first(), { attendre: 1500 });
  await cliquerPlace(partie, "A07");
  await partie.legende("Le serveur compare chaque place au véhicule : ici, la hauteur est limitée à 2,10 m.", 5500);

  await partie.cliquer(page.locator(".gab-puce").first());
  await partie.cliquer(page.locator(".gab-grille button").filter({ hasText: "Moyen" }), { attendre: 1200 });
  await cliquerPlace(partie, "A07");
  await partie.legende("Avec une voiture moyenne, la même place convient.", 3500);

  // Réservation payée d'avance, puis annulation remboursée
  await partie.legende("Une seule action : réserver, maintenant ou plus tard.", 500);
  await reserverPlusTard(partie, "A04", "Dans 1 h");
  await partie.legende("Retour des enseignants : une réservation gratuite bloque une place pour rien.", 5000);
  await partie.legende("On paie donc le créneau en réservant, remboursé si on annule 30 min avant.", 4500);
  await partie.cliquer(page.getByRole("button", { name: /^Payer et réserver/ }), { attendre: 1800 });
  await partie.legende("Réservation confirmée : elle est « à venir », le créneau est payé.", 4500);

  await partie.defiler(500);
  await partie.cliquer(page.getByRole("button", { name: "Annuler ma réservation" }));
  await partie.legende("Avant d'annuler, le client sait s'il sera remboursé.", 4500);
  await partie.cliquer(page.getByRole("button", { name: "Oui, annuler" }), { attendre: 1200 });
  await page.evaluate(() => window.scrollTo({ top: 0, behavior: "smooth" }));
  await partie.legende("Annulée plus de 30 min avant l'arrivée : remboursée en entier.", 4500);

  // Nouvelle réservation tout de suite : plus remboursable, puis arrivée
  await partie.cliquer(page.getByRole("link", { name: "Réserver une autre place" }), { attendre: 1500 });
  await reserverPlusTard(partie, "A04", "Maintenant");
  await partie.legende("Arrivée dans moins de 30 min : l'appli prévient qu'il n'y aura pas de remboursement.", 5000);
  await partie.legende("Sans présentation dans les 15 min, la place est libérée et rien n'est remboursé.", 4000);
  await partie.cliquer(page.getByRole("button", { name: /^Payer et réserver/ }), { attendre: 1800 });
  await partie.cliquer(page.getByRole("button", { name: "Je suis arrivé" }), { attendre: 1800 });
  await partie.legende("À l'arrivée, le stationnement démarre sans repayer, jusqu'à la fin du créneau.", 5000);

  // Alerte de fin : le stationnement de démo de Camille se termine dans quelques minutes
  const session = await jeton(COMPTES.conductrice);
  const paiements = await (await fetch(`${API}/api/auth/moi/paiements`, { headers: { Authorization: `Bearer ${session.jeton}` } })).json();
  const presque = paiements.find((p) => new Date(p.finPrevue) > new Date() && new Date(p.finPrevue) - new Date() < 10 * 60_000);
  if (presque) {
    await page.goto(`${APP}/stationnement-actif?stationnementId=${presque.stationnementId}`);
    await partie.legende("10 min avant la fin, une alerte propose de prolonger en deux clics.", 5000);
  }

  await page.goto(`${APP}/mon-compte`);
  await partie.legende("Tout est au même endroit : stationnement, réservations, paiements, amendes.", 4500);

  // L'amende relevée par l'agent sur son utilitaire EF-456-GH : prévenue, elle la paie en ligne
  await partie.cliquer(page.getByText(/amende.* à payer/), { attendre: 1200 });
  await partie.legende("L'amende relevée par l'agent est arrivée dans son compte, avec le montant et le motif.", 4500);
  await partie.cliquer(page.getByRole("button", { name: /^Payer 35,00/ }).first(), { attendre: 2500 });
  await partie.legende("Elle la paie en ligne : l'amende passe à « payée » et ne peut plus être payée deux fois.", 5000);
  await page.goto(`${APP}/mon-compte?vue=paiements`);
  await partie.legende("Son historique fait le total de ce qu'elle a dépensé, remboursements déduits.", 4500);
}
