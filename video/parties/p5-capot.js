import { readFileSync } from "node:fs";
import { API, APP, COMPTES, JOURNAL_SERVEUR, jeton, pause, urlCarton } from "../lib.js";

const echapper = (t) => t.replace(/&/g, "&amp;").replace(/</g, "&lt;");

async function requeteH2(partie, sql) {
  const requete = partie.page.frame({ name: "h2query" });
  const zone = requete.locator("textarea#sql").first(); // le second #sql est un champ caché du formulaire d'envoi
  await zone.click();
  await zone.fill("");
  await zone.pressSequentially(sql, { delay: 18 });
  await pause(300);
  await requete.locator('input[type="button"]').first().click();
  await pause(900);
  await agrandirH2(partie);
  await pause(600);
}

/** La console H2 est écrite petit : on grossit la requête et le résultat pour qu'ils restent lisibles en vidéo. */
async function agrandirH2(partie) {
  for (const nom of ["h2query", "h2result"]) {
    const cadre = partie.page.frame({ name: nom });
    await cadre?.addStyleTag({ content: "body{zoom:1.7} textarea#sql{font-size:13px}" }).catch(() => {});
  }
}

export default async function capot(partie, donnees) {
  const { page } = partie;
  await partie.carton("Sous le capot", "Ce qui ne se voit pas à l'écran, mais qu'on peut prouver.");

  // Les 3 blocs
  await page.goto(urlCarton("schema.html", { mode: "ok" }));
  await partie.legende("Trois blocs : l'écran affiche, le serveur décide, la base garde la trace.", 9500);
  await page.goto(urlCarton("schema.html", { mode: "refus" }));
  await partie.legende("Chaque route de l'API vérifie le rôle avant de lire la moindre donnée.", 6500);

  // Base de données (console H2, base de la démo)
  await page.goto(`${API}/h2-console/`);
  await page.locator('input[type="submit"]').click();
  await page.waitForTimeout(1800);
  await agrandirH2(partie);
  await requeteH2(partie, "SHOW TABLES;");
  await partie.legende("La base de données : une table par notion du métier.", 5000);
  await requeteH2(partie, "SELECT reference, statut, debut, fin, montant_paye, montant_rembourse, cree_le FROM reservation ORDER BY id DESC;");
  await partie.legende("Chaque action laisse une trace datée par le serveur : ici, les réservations de Camille.", 5500);
  await requeteH2(partie, "SELECT email, role, mot_de_passe_hash FROM utilisateur;");
  await partie.legende("Mots de passe hachés avec BCrypt ($2a$10$…), un sel différent par compte.", 5500);
  await requeteH2(partie, "SELECT jeton_hash, cree_le, expire_le FROM session_utilisateur;");
  await partie.legende("La base garde l'empreinte du jeton de session, pas le jeton : une fuite n'ouvre aucun compte.", 6000);
  await requeteH2(partie, "SELECT id, montant, moyen, statut, reference_transaction, date_paiement FROM paiement ORDER BY id DESC;");
  await partie.legende("Paiements : montant, moyen, statut, référence. Aucune colonne pour le numéro de carte.", 6000);

  // Rôles vérifiés par l'API : requêtes réelles
  const conductrice = await jeton(COMPTES.conductrice);
  await partie.panneau(
    "Le rôle est vérifié par l'API",
    `<p class="sous">Requêtes réelles envoyées à l'API depuis le navigateur.</p><div id="reqs"></div>`
  );
  await page.evaluate(async (j) => {
    const essais = [
      ["Conducteur", "/api/gestionnaire/occupation", j],
      ["Conducteur", "/api/infractions", j],
      ["Sans compte", "/api/gestionnaire/occupation", null],
      ["Sans compte", "/api/reservations", null],
    ];
    const zone = document.getElementById("reqs");
    for (const [qui, url, jeton] of essais) {
      const ligne = document.createElement("div");
      ligne.className = "req";
      ligne.innerHTML = `<span>${qui}</span><code>GET ${url}</code><span class="st">…</span>`;
      zone.appendChild(ligne);
      await new Promise((r) => setTimeout(r, 700));
      const r = await fetch(url, { headers: jeton ? { Authorization: `Bearer ${jeton}` } : {} });
      ligne.classList.add("fait");
      const st = ligne.querySelector(".st");
      st.textContent = `${r.status} ${r.status === 403 ? "Refusé" : r.status === 401 ? "Non connecté" : ""}`;
      st.classList.add(r.ok ? "o" : "k");
      await new Promise((r) => setTimeout(r, 900));
    }
  }, conductrice.jeton);
  await partie.legende("Cacher un bouton ne suffit pas : le serveur refuse (403 mauvais rôle, 401 sans session).", 6500);

  // Connexion : même message pour un mauvais mot de passe et un e-mail inconnu
  await page.goto(`${APP}/connexion`);
  await page.evaluate(() => localStorage.removeItem("parkandsee.session"));
  await page.reload();
  const email = page.locator('input[type="email"]');
  const mdp = page.locator('input[type="password"]');
  await partie.taper(email, COMPTES.conductrice);
  await partie.taper(mdp, "mauvais-mot-de-passe");
  await partie.cliquer(page.getByRole("button", { name: "Se connecter" }), { attendre: 1200 });
  await email.fill("");
  await partie.taper(email, "inconnu@example.com");
  await partie.cliquer(page.getByRole("button", { name: "Se connecter" }), { attendre: 1200 });
  await partie.legende("Même réponse dans les deux cas : on ne révèle pas quels comptes existent.", 5500);

  // Journal du serveur : la carte est masquée
  const journal = readFileSync(JOURNAL_SERVEUR, "utf8");
  const lignes = journal.split("\n").filter((l) => /Paiement accepté|Réservation payée/.test(l))
    .map((l) => l.replace(/^.*?(Paiement accepté|Réservation payée)/, "$1"));
  const occurrences = (journal.match(/4242/g) || []).length;
  await partie.panneau(
    "Journal du serveur pendant cette démo",
    `<p class="sous">Lignes réelles du journal, écrites au moment des paiements faits plus haut (carte de test 4242 4242 4242 4242).</p>
     <pre>${lignes.map(echapper).join("\n").replace(/numeroCarte=(masqué|absent)/g, "<mark>numeroCarte=$1</mark>")}</pre>
     <div class="req fait"><span>Recherche</span><code>« 4242 » dans tout le journal du serveur</code><span class="st o">${occurrences} résultat${occurrences > 1 ? "s" : ""}</span></div>`
  );
  await partie.legende("Le numéro de carte n'est jamais écrit : ni en base, ni dans les logs, ni dans les erreurs.", 6500);
  await partie.carton("Paiement simulé", "Aucun débit réel. En production, on passerait par un prestataire certifié PCI-DSS.", 4500);

  // RGPD
  await partie.connecter(COMPTES.conductrice);
  await page.goto(`${APP}/mon-compte?vue=profil`);
  await partie.legende("RGPD : l'utilisateur voit et corrige ses données (nom, e-mail).", 5000);
  await page.goto(urlCarton("rgpd.html"));
  await partie.legende("On préfère montrer nos limites que les cacher.", 7000);

  // Tests automatisés : sortie réelle de ./mvnw test, lancée juste avant le tournage
  await partie.panneau(
    "Tests automatisés",
    `<p class="sous">Sortie réelle de <code>./mvnw test</code> sur develop, lancée juste avant le tournage.</p><pre>${echapper(donnees.sortieTests)}</pre>`
  );
  await partie.legende(`${donnees.nombreTests} tests automatisés, tous verts.`, 5000);
}
