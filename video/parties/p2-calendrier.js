import { APP, COMPTES, paiementsStripe, pause } from "../lib.js";

export default async function calendrier(partie, donnees) {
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

  // Les vrais e-mails reçus dans la boîte locale Mailpit
  const mailpit = await fetch("http://localhost:8025/api/v1/messages").then((r) => r.ok).catch(() => false);
  if (mailpit) {
    await page.goto("http://localhost:8025/");
    await pause(1500);
    await partie.legende("Les e-mails partent vraiment : confirmation de réservation, avis d'amende (boîte de test Mailpit).", 5000);
    const avis = page.getByText(/Avis d'amende/).first();
    if (await avis.count()) {
      await partie.cliquer(avis, { attendre: 1500 });
      await partie.legende("L'avis d'amende : référence, motif, lieu, montant, et comment payer en ligne.", 5000);
    }
  }

  // Les vrais paiements de cette démo, lus dans Stripe (mode test, aucun débit)
  const stripe = await paiementsStripe(donnees.debutTournage);
  if (stripe) {
    await partie.panneau(
      "Dans Stripe : les paiements de cette démo",
      `<p class="sous">Lus à l'instant dans le compte Stripe en mode test (aucun débit réel). Le numéro de carte n'est jamais passé par notre serveur.</p>
       ${stripe.paiements.map((p) => `<div class="req fait"><code>${p.id.slice(0, 14)}…</code><span>${p.description ?? ""}</span><span class="st o">${(p.amount / 100).toFixed(2).replace(".", ",")} € · ${p.status === "succeeded" ? "réussi" : p.status}</span></div>`).join("")}
       ${stripe.remboursements.map((r) => `<div class="req fait"><code>${r.id.slice(0, 14)}…</code><span>Remboursement de ${r.payment_intent?.slice(0, 14)}…</span><span class="st k">− ${(r.amount / 100).toFixed(2).replace(".", ",")} €</span></div>`).join("")}`
    );
    await partie.legende("Paiements et remboursements réels chez Stripe, en mode test : c'est le vrai circuit de paiement.", 6000);
  }
  await pause(300);
}
