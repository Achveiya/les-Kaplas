import { APP, COMPTES, pause } from "../lib.js";

async function controler(partie, plaque) {
  const { page } = partie;
  const ligne = page.locator(".ag-vehicule").filter({ hasText: plaque });
  if (await ligne.count()) {
    await partie.cliquer(ligne.getByRole("link", { name: "Contrôler" }), { attendre: 1200 });
  } else {
    await partie.taper(page.getByLabel("Plaque d'immatriculation"), plaque);
    await partie.cliquer(page.getByRole("button", { name: "Contrôler" }), { attendre: 1200 });
  }
}

export default async function agent(partie, { photo }) {
  const { page } = partie;
  await partie.carton("L'agent de contrôle", "Contrôler une plaque, verbaliser seulement quand c'est justifié.");
  await partie.connecter(COMPTES.agent);
  await page.goto(`${APP}/agent`);
  await page.waitForSelector(".ag-vehicule");
  await partie.legende("Sami voit d'abord les véhicules à contrôler, triés par retard.", 5000);

  await controler(partie, "GH-789-JK");
  await partie.legende("En règle : le temps restant, rien d'autre à faire.", 4500);
  await partie.cliquer(page.getByRole("link", { name: "← Retour" }), { attendre: 1000 });

  await controler(partie, "GH-221-KL");
  await partie.legende("Tolérance de 10 min : un petit retard n'est pas traité comme une fraude.", 5500);
  await partie.cliquer(page.getByRole("link", { name: "← Retour" }), { attendre: 1000 });

  await controler(partie, "EF-456-GH");
  await partie.legende("Au-delà, l'infraction est constatée : le dépassement est le chiffre principal.", 4500);
  await partie.cliquer(page.getByRole("link", { name: "Verbaliser" }), { attendre: 1500 });

  await partie.defiler(700);
  await page.setInputFiles("#vrb-photo", photo);
  await pause(800);
  await page.locator("#vrb-photo").scrollIntoViewIfNeeded();
  await partie.legende("L'agent joint une photo du véhicule comme preuve.", 5000);
  await partie.cliquer(page.getByRole("button", { name: "Vérifier la verbalisation" }), { attendre: 1000 });
  await partie.cliquer(page.getByRole("button", { name: "Valider et transmettre" }), { attendre: 2500 });
  await partie.legende("Le procès-verbal est transmis au service de verbalisation (5 relances si l'envoi échoue).", 5000);
  await partie.legende("Le conducteur est prévenu tout de suite par e-mail, et peut payer en ligne.", 4000);
  await partie.defiler(500);
  await partie.legende("La photo est jointe au procès-verbal.", 3500);

  await page.goto(`${APP}/verbalisation?plaque=EF-456-GH`);
  await pause(1500);
  await partie.legende("Pas deux procès-verbaux pour le même dépassement : le motif est bloqué.", 5000);

  await page.goto(`${APP}/controle-historique`);
  await page.waitForSelector(".his-ligne");
  await partie.cliquer(page.getByRole("button", { name: "Voir la photo" }).first(), { attendre: 1500 });
  await partie.legende("Dans l'historique, l'heure est fixée par le serveur : le téléphone ne peut pas tricher.", 5000);
}
