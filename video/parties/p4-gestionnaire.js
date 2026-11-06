import { APP, COMPTES, pause } from "../lib.js";

const deux = (n) => String(n).padStart(2, "0");
const heure = (d) => `${deux(d.getHours())}:00`;
function dateLocale(d) {
  return `${d.getFullYear()}-${deux(d.getMonth() + 1)}-${deux(d.getDate())}T${deux(d.getHours())}:${deux(d.getMinutes())}`;
}

export default async function gestionnaire(partie, donnees) {
  const { page } = partie;
  await partie.carton("Le gestionnaire", "Piloter les parkings avec des données, pas au jugé.");
  await partie.connecter(COMPTES.gestionnaire);
  await page.goto(`${APP}/`);
  await page.waitForSelector(".suo-graphique", { timeout: 15000 });
  await partie.legende("Nathalie arrive directement sur le suivi de l'occupation.", 4500);
  await partie.legende("Un relevé tous les quarts d'heure, gardé pour anticiper la demande.", 5000);
  const filtreParking = page.locator(".suo-filtres select").first();
  await partie.cliquer(filtreParking, { attendre: 300 });
  await filtreParking.selectOption({ label: "Parking Gare Centrale" });
  await pause(1500);
  await partie.legende("Filtre par parking et par période.", 4000);

  // Règle d'accès : la zone A de la gare n'ouvre que sur une plage horaire qui exclut l'heure qui vient
  await partie.cliquer(page.getByRole("link", { name: "Allocations" }), { attendre: 1500 });
  const champ = (nom) => page.locator("label.alo-champ").filter({ hasText: nom }).locator("select, input").first();
  await champ("Parking").selectOption({ label: "Parking Gare Centrale" });
  await pause(600);
  await champ("Zone").selectOption({ index: 1 });
  await pause(600);
  await partie.cliquer(page.getByRole("button", { name: "Gérer les règles d'accès" }), { attendre: 1000 });
  const ouverture = new Date(Date.now() + 3 * 3_600_000);
  const fermeture = new Date(Date.now() + 6 * 3_600_000);
  const modale = page.locator("form").filter({ hasText: "Ajouter une restriction" });
  await modale.locator('input[type="time"]').nth(0).fill(heure(ouverture));
  await modale.locator('input[type="time"]').nth(1).fill(heure(fermeture));
  await partie.legende(`Règles par zone : type de véhicule, plage horaire (ici ${heure(ouverture)}–${heure(fermeture)}), liste blanche.`, 4500);
  await partie.cliquer(page.getByRole("button", { name: "Appliquer immédiatement" }), { attendre: 1200 });
  await partie.cliquer(page.getByRole("button", { name: "Fermer" }).first());
  donnees.zoneRegle = true;

  // Côté conducteur : réservation hors plage, refusée tout de suite
  await partie.connecter(COMPTES.conductrice);
  await page.goto(`${APP}/reservation?placeId=${donnees.placeA07}`);
  await partie.cliquer(page.locator("label").filter({ hasText: "Dans 1 h" }).first());
  await partie.cliquer(page.getByRole("button", { name: /^Continuer/ }), { attendre: 1000 });
  await partie.cliquer(page.getByRole("button", { name: /^Payer et réserver/ }), { attendre: 1800 });
  await partie.legende("La règle s'applique tout de suite, sur l'heure du créneau réservé : rien n'est payé.", 5500);

  // Allocation d'une place à un employé
  await partie.connecter(COMPTES.gestionnaire);
  await page.goto(`${APP}/allocations`);
  await pause(1200);
  await champ("Parking").selectOption({ label: "Parking Gare Centrale" });
  await pause(500);
  await champ("Zone").selectOption({ index: 1 });
  await pause(500);
  await champ("Place").selectOption({ index: 2 });
  await champ("Employé").selectOption({ index: 1 });
  await champ("Fin").fill(dateLocale(new Date(Date.now() + 4 * 3_600_000)));
  await partie.cliquer(page.getByRole("button", { name: "Allouer la place" }), { attendre: 1800 });
  await partie.legende("Une place attribuée à un employé disparaît de l'offre publique.", 5000);
}
