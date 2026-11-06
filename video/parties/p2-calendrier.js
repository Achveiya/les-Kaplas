import { APP, COMPTES, pause } from "../lib.js";

export default async function calendrier(partie) {
  const { page } = partie;
  await partie.connecter(COMPTES.conductrice);
  await page.goto(`${APP}/mon-compte?vue=calendrier`);
  await page.waitForSelector(".cal-option");
  await partie.cliquer(page.locator(".cal-option").filter({ hasText: "Apple Calendrier" }));
  await partie.cliquer(page.getByRole("button", { name: "Connecter mon calendrier" }), { attendre: 1200 });
  await partie.legende("Les réservations s'ajoutent à l'agenda pro, sans double saisie.", 5000);
  const adresse = await page.locator(".cal-ligne-copie input").inputValue();
  const chemin = new URL(adresse).pathname;

  await partie.panneau(
    "Le flux lu par l'agenda",
    `<p class="sous">Abonnement par lien secret (format iCalendar), lu par Apple Calendrier, Thunderbird, Google Agenda, Outlook.</p>
     <div id="evts"></div><pre id="brut"></pre>`
  );
  await page.evaluate(async (c) => {
    const ics = (await (await fetch(c)).text()).replace(/\r\n /g, "");
    const evenements = ics.split("BEGIN:VEVENT").slice(1).map((e) => {
      const champ = (n) => (e.match(new RegExp(`^${n}:(.*)$`, "m")) || [])[1] || "";
      return { titre: champ("SUMMARY").replace(/\\,/g, ","), statut: champ("STATUS"), uid: champ("UID") };
    });
    document.getElementById("evts").innerHTML = evenements
      .map((e) => `<div class="req fait"><code>${e.statut === "CANCELLED" ? "Annulé" : "Confirmé"}</code><span>${e.titre}</span><span class="st ${e.statut === "CANCELLED" ? "k" : "o"}">${e.statut}</span></div>`)
      .join("");
    const premier = "BEGIN:VEVENT" + ics.split("BEGIN:VEVENT")[1].split("END:VEVENT")[0] + "END:VEVENT";
    document.getElementById("brut").innerHTML = premier
      .replace(/</g, "&lt;")
      .replace(/^(UID|STATUS|SEQUENCE|SUMMARY):.*$/gm, (l) => `<mark>${l}</mark>`);
  }, chemin);
  await partie.legende("Vu dans l'agenda : la réservation, avec le lieu et un rappel 15 min avant.", 5000);
  await partie.legende("Si elle est annulée, le même événement est mis à jour (même UID) : pas de doublon.", 5500);
  await pause(300);
}
