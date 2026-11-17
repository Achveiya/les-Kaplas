// Fabrique la vidéo de démo de Park & See (soutenance du 17/11), d'après scenario-video-park-and-see.md.
//
//   node fabriquer.js            tout : tests, tournage des 7 parties, montage MP4
//   node fabriquer.js p3 p1      ne tourne que ces parties (pour les mettre au point), sans montage
//
// Prérequis : le frontend tourne (cd frontend && npm run dev) ; ffmpeg et Google Chrome installés.
// Le backend est (re)lancé par ce script sur une base de démo neuve.
import { execSync } from "node:child_process";
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import {
  API,
  PROJET,
  SORTIE,
  arreterServeur,
  fermerNavigateur,
  monter,
  nouvellePartie,
  ouvrirNavigateur,
  relancerServeur,
  viderMailpit,
  verifierFrontend,
} from "./lib.js";
import ouverture from "./parties/p0-ouverture.js";
import conducteur from "./parties/p1-conducteur.js";
import calendrier from "./parties/p2-calendrier.js";
import agent from "./parties/p3-agent.js";
import gestionnaire from "./parties/p4-gestionnaire.js";
import capot from "./parties/p5-capot.js";
import fin from "./parties/p6-fin.js";

const DESTINATION = join(PROJET, "documents", "demo", "park-and-see-demo-soutenance.mp4");

// Ordre de tournage : l'agent d'abord (GH-221-KL n'est en « dépassement léger » que quelques minutes après le
// démarrage du serveur), puis le reste ; « sous le capot » après les parcours, pour que leurs données soient en base.
const TOURNAGE = [
  ["p3", agent],
  ["p0", ouverture],
  ["p1", conducteur],
  ["p2", calendrier],
  ["p4", gestionnaire],
  ["p5", capot],
  ["p6", fin],
];
const MONTAGE = ["p0", "p1", "p2", "p3", "p4", "p5", "p6"];

/** Tests du backend, lancés avant le serveur (ils partagent le dossier target/). */
function lancerTests() {
  console.log("▶ Tests du backend…");
  let sortie;
  try {
    sortie = execSync("./mvnw -B test 2>&1", {
      cwd: join(PROJET, "backend"),
      env: { ...process.env, JAVA_HOME: process.env.JAVA_HOME ?? "/usr/lib/jvm/java-21-openjdk" },
      maxBuffer: 64 * 1024 * 1024,
    }).toString();
  } catch (e) {
    throw new Error("Des tests échouent : la vidéo ne peut pas annoncer « tous verts ».\n" + e.stdout?.toString().slice(-3000));
  }
  const classes = sortie.split("\n").filter((l) => /Tests run: \d+.* -- in /.test(l))
    .map((l) => l.replace(/^\[INFO\] /, "").replace(/, Time elapsed: [\d.]+ s/, "").replace("fr.kaplas.parkandsee.", ""));
  const total = sortie.split("\n").filter((l) => /^\[INFO\] Tests run: \d+, Failures: 0, Errors: 0, Skipped: \d+$/.test(l)).pop();
  const nombre = Number(total.match(/Tests run: (\d+)/)[1]);
  return { nombreTests: nombre, sortieTests: [...classes, "", total.replace("[INFO] ", ""), "BUILD SUCCESS"].join("\n") };
}

/** Photo de démonstration du véhicule verbalisé (dessin, pas une vraie photo). */
async function fabriquerPhoto(navigateur) {
  const page = await navigateur.newPage({ viewport: { width: 1200, height: 800 } });
  await page.setContent(`<body style="margin:0;background:linear-gradient(#cfd6de,#9aa3ad 62%,#5b636c)">
    <svg width="1200" height="800" viewBox="0 0 1200 800">
      <rect x="0" y="560" width="1200" height="240" fill="#4b5259"/><line x1="0" y1="640" x2="1200" y2="640" stroke="#e8e8e8" stroke-width="6" stroke-dasharray="60 40"/>
      <rect x="330" y="150" width="540" height="420" rx="40" fill="#f2f3f5" stroke="#9aa1a9" stroke-width="6"/>
      <rect x="380" y="200" width="440" height="160" rx="14" fill="#2d3640"/>
      <rect x="350" y="400" width="80" height="50" rx="8" fill="#c0392b"/><rect x="770" y="400" width="80" height="50" rx="8" fill="#c0392b"/>
      <rect x="470" y="440" width="260" height="62" rx="6" fill="#fff" stroke="#1b1b1b" stroke-width="4"/>
      <rect x="470" y="440" width="34" height="62" fill="#1d4ed8"/><rect x="696" y="440" width="34" height="62" fill="#1d4ed8"/>
      <text x="600" y="485" font-family="DejaVu Sans Mono" font-size="34" font-weight="700" text-anchor="middle">EF-456-GH</text>
      <rect x="360" y="560" width="110" height="40" rx="10" fill="#1f1f1f"/><rect x="730" y="560" width="110" height="40" rx="10" fill="#1f1f1f"/>
      <text x="40" y="770" font-family="DejaVu Sans" font-size="26" fill="#fff">Photo de démonstration · place A15 · Cité Descartes</text>
    </svg></body>`);
  const chemin = join(SORTIE, "photo-demo.jpg");
  await page.screenshot({ path: chemin, type: "jpeg", quality: 85 });
  await page.close();
  return chemin;
}

async function placeA07() {
  const zones = await (await fetch(`${API}/api/parkings/1/zones`)).json();
  const zoneA = zones.find((z) => z.code === "A");
  const places = await (await fetch(`${API}/api/zones/${zoneA.id}/places`)).json();
  return places.find((p) => p.numero === "A07").id;
}

async function principal() {
  // --montage : remonte la vidéo à partir des parties déjà tournées (sortie/brut/*.json), sans retourner.
  if (process.argv.includes("--montage")) {
    const parties = MONTAGE.map((nom) => JSON.parse(readFileSync(join(SORTIE, "brut", `${nom}.json`), "utf8")));
    const { duree } = monter(parties, DESTINATION);
    console.log(`✓ ${DESTINATION} (${Math.round(duree / 1000)} s)`);
    return;
  }
  const choix = process.argv.slice(2);
  const tournage = choix.length ? TOURNAGE.filter(([nom]) => choix.includes(nom)) : TOURNAGE;
  mkdirSync(SORTIE, { recursive: true });
  await verifierFrontend();

  const donnees = choix.length ? { nombreTests: 0, sortieTests: "(tests non relancés en tournage partiel)" } : lancerTests();
  console.log(`▶ Serveur sur une base de démo neuve…`);
  await viderMailpit();
  donnees.debutTournage = Date.now();
  await relancerServeur();
  const navigateur = await ouvrirNavigateur();
  donnees.photo = await fabriquerPhoto(navigateur);
  donnees.placeA07 = await placeA07();

  const resultats = {};
  for (const [nom, tourner] of tournage) {
    console.log(`▶ Tournage ${nom}…`);
    const partie = await nouvellePartie(nom);
    try {
      await tourner(partie, donnees);
    } catch (e) {
      await partie.page.screenshot({ path: join(SORTIE, `erreur-${nom}.png`) }).catch(() => {});
      await partie.fin().catch(() => {});
      throw new Error(`Partie ${nom} : ${e.message}`);
    }
    resultats[nom] = await partie.fin();
    console.log(`  ✓ ${nom} : ${(resultats[nom].duree / 1000).toFixed(1)} s, ${resultats[nom].legendes.length} légendes`);
  }
  await fermerNavigateur();
  arreterServeur();

  if (!choix.length) {
    console.log("▶ Montage…");
    const { srt, duree } = monter(MONTAGE.map((nom) => resultats[nom]), DESTINATION);
    writeFileSync(join(SORTIE, "resume.json"), JSON.stringify({ destination: DESTINATION, srt, dureeSecondes: Math.round(duree / 1000) }, null, 2));
    console.log(`✓ ${DESTINATION} (${Math.round(duree / 1000)} s)`);
  }
}

principal().catch((e) => {
  console.error("✗", e.message);
  arreterServeur();
  fermerNavigateur().finally(() => process.exit(1));
});
