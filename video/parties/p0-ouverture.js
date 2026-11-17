import { APP, pause, urlCarton } from "../lib.js";

export default async function ouverture(partie) {
  const { page } = partie;
  await page.goto(urlCarton("ouverture.html"));
  await pause(5000);
  await page.goto(`${APP}/connexion`);
  await partie.legende("Trois rôles : conducteur, agent de contrôle, gestionnaire.", 5000);
}
