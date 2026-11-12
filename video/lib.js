// Outils communs à la fabrication de la vidéo : serveur, enregistrement, curseur visible, légendes chronométrées.
import { spawn, execSync } from "node:child_process";
import { mkdirSync, readFileSync, writeFileSync, existsSync, symlinkSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import { chromium } from "playwright";

export const RACINE = dirname(fileURLToPath(import.meta.url));
export const PROJET = join(RACINE, "..");
export const SORTIE = join(RACINE, "sortie");
export const APP = "http://localhost:3000";
export const API = "http://localhost:8080";
export const JOURNAL_SERVEUR = join(SORTIE, "serveur.log");
export const MOT_DE_PASSE_DEMO = "demo-kaplas"; // mot de passe des comptes fictifs du jeu de données de test
export const COMPTES = {
  conductrice: "camille.martin@example.com",
  agent: "sami.durand@example.com",
  gestionnaire: "nathalie.roux@example.com",
};

const LARGEUR = 1536;
const HAUTEUR = 864;

export const pause = (ms) => new Promise((r) => setTimeout(r, ms));

// ---------- serveur ----------

let serveur = null;

/** (Re)démarre le backend sur une base de démo neuve et attend « Started ». */
export async function relancerServeur() {
  arreterServeur();
  try {
    execSync("fuser -k 8080/tcp", { stdio: "ignore" });
  } catch {
    // rien n'écoutait sur 8080
  }
  await pause(1500);
  mkdirSync(SORTIE, { recursive: true });
  writeFileSync(JOURNAL_SERVEUR, "");
  serveur = spawn("./mvnw", ["-B", "-q", "spring-boot:run"], {
    cwd: join(PROJET, "backend"),
    env: { ...process.env, JAVA_HOME: process.env.JAVA_HOME ?? "/usr/lib/jvm/java-21-openjdk" },
    detached: true,
  });
  const ecrire = (morceau) => writeFileSync(JOURNAL_SERVEUR, morceau, { flag: "a" });
  serveur.stdout.on("data", ecrire);
  serveur.stderr.on("data", ecrire);
  for (let i = 0; i < 240; i++) {
    if (readFileSync(JOURNAL_SERVEUR, "utf8").includes("Started ParkAndSeeApplication")) {
      await pause(1000);
      return;
    }
    await pause(500);
  }
  throw new Error("Le backend n'a pas démarré (voir sortie/serveur.log)");
}

export function arreterServeur() {
  if (serveur) {
    try {
      process.kill(-serveur.pid);
    } catch {
      // déjà arrêté
    }
    serveur = null;
  }
}

export async function verifierFrontend() {
  const reponse = await fetch(APP).catch(() => null);
  if (!reponse?.ok) throw new Error("Le frontend ne répond pas sur http://localhost:3000 : lancez `npm run dev` dans frontend/.");
}

// ---------- API (préparation hors champ) ----------

export async function jeton(email) {
  const r = await fetch(`${API}/api/auth/connexion`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email, motDePasse: MOT_DE_PASSE_DEMO }),
  });
  if (!r.ok) throw new Error(`Connexion impossible pour ${email}`);
  return r.json();
}

// ---------- services externes de la démo ----------

/** Vide la boîte Mailpit avant le tournage (si elle tourne). */
export async function viderMailpit() {
  await fetch("http://localhost:8025/api/v1/messages", { method: "DELETE" }).catch(() => {});
}

/**
 * Les paiements et remboursements Stripe créés depuis `depuis` (ms), lus avec la clé de test de backend/.env.local.
 * La clé n'est jamais affichée ; null sans clé.
 */
export async function paiementsStripe(depuis) {
  const fichier = join(PROJET, "backend", ".env.local");
  if (!existsSync(fichier)) return null;
  const cle = (readFileSync(fichier, "utf8").match(/^STRIPE_SECRET_KEY=(sk_test_\S+)/m) || [])[1];
  if (!cle) return null;
  const creeDepuis = Math.floor((depuis ?? Date.now() - 3_600_000) / 1000);
  const lire = async (ressource) => {
    const r = await fetch(`https://api.stripe.com/v1/${ressource}?limit=10&created[gte]=${creeDepuis}`, {
      headers: { Authorization: `Bearer ${cle}` },
    });
    return r.ok ? (await r.json()).data : [];
  };
  return { paiements: await lire("payment_intents"), remboursements: await lire("refunds") };
}

// ---------- navigateur ----------

let navigateur = null;

/**
 * L'enregistrement vidéo de Playwright passe par « son » ffmpeg. Pour ne rien télécharger, on lui donne celui du
 * système (qui sait encoder en VP8), par un lien dans sortie/navigateurs (PLAYWRIGHT_BROWSERS_PATH, voir package.json).
 */
function preparerFfmpeg() {
  const dossier = process.env.PLAYWRIGHT_BROWSERS_PATH;
  if (!dossier) return;
  for (const revision of ["1010", "1011", "1013"]) {
    const cible = join(dossier, `ffmpeg-${revision}`);
    mkdirSync(cible, { recursive: true });
    const lien = join(cible, "ffmpeg-linux");
    if (!existsSync(lien)) symlinkSync(execSync("command -v ffmpeg").toString().trim(), lien);
    writeFileSync(join(cible, "INSTALLATION_COMPLETE"), "");
  }
}

export async function ouvrirNavigateur() {
  preparerFfmpeg();
  navigateur = await chromium.launch({ channel: "chrome", headless: true });
  return navigateur;
}

export async function fermerNavigateur() {
  await navigateur?.close();
}

/** Curseur et clics visibles dans la vidéo (un enregistrement sans tête n'affiche pas la souris). */
const SCRIPT_CURSEUR = `
  window.addEventListener('DOMContentLoaded', () => {
    const c = document.createElement('div');
    c.id = '__curseur';
    c.style.cssText = 'position:fixed;left:-50px;top:-50px;width:22px;height:22px;margin:-3px 0 0 -3px;z-index:2147483647;pointer-events:none;transition:transform .08s';
    c.innerHTML = '<svg width="22" height="22" viewBox="0 0 24 24"><path d="M3 2l7 19 2.5-7.5L20 11z" fill="#111" stroke="#fff" stroke-width="1.5"/></svg>';
    document.body.appendChild(c);
    document.addEventListener('mousemove', (e) => { c.style.left = e.clientX + 'px'; c.style.top = e.clientY + 'px'; }, true);
    document.addEventListener('mousedown', (e) => {
      const r = document.createElement('div');
      r.style.cssText = 'position:fixed;left:' + (e.clientX - 18) + 'px;top:' + (e.clientY - 18) + 'px;width:36px;height:36px;border-radius:50%;border:3px solid #1D6FE0;z-index:2147483646;pointer-events:none;transition:all .45s ease-out;opacity:.9';
      document.body.appendChild(r);
      requestAnimationFrame(() => { r.style.transform = 'scale(1.6)'; r.style.opacity = '0'; });
      setTimeout(() => r.remove(), 600);
    }, true);
  });
`;

/**
 * Une partie de la vidéo : un contexte de navigateur qui s'enregistre, et un journal de légendes chronométrées
 * depuis le début de l'enregistrement.
 */
export async function nouvellePartie(nom) {
  const dossier = join(SORTIE, "brut", nom);
  mkdirSync(dossier, { recursive: true });
  const contexte = await navigateur.newContext({
    viewport: { width: LARGEUR, height: HAUTEUR },
    recordVideo: { dir: dossier, size: { width: LARGEUR, height: HAUTEUR } }, // agrandi en 1920×1080 au montage
    locale: "fr-FR",
    timezoneId: "Europe/Paris",
  });
  await contexte.addInitScript(SCRIPT_CURSEUR);
  const page = await contexte.newPage();
  const debut = Date.now();
  const legendes = [];
  let legendeOuverte = null;

  const partie = {
    nom,
    page,
    contexte,
    /** Affiche une légende (fermée par la suivante ou par fin()), puis attend au moins `ms`. */
    async legende(texte, ms = 3500) {
      partie.finLegende();
      legendeOuverte = { texte, debut: Date.now() - debut };
      await pause(ms);
    },
    finLegende() {
      if (legendeOuverte) {
        legendes.push({ ...legendeOuverte, fin: Date.now() - debut });
        legendeOuverte = null;
      }
    },
    /** Glisse la souris jusqu'à l'élément, puis clique. */
    async cliquer(cible, { attendre = 600 } = {}) {
      const element = typeof cible === "string" ? page.locator(cible).first() : cible;
      await element.scrollIntoViewIfNeeded();
      const boite = await element.boundingBox();
      if (boite) await page.mouse.move(boite.x + boite.width / 2, boite.y + boite.height / 2, { steps: 18 });
      await pause(250);
      await element.click();
      await pause(attendre);
    },
    async taper(cible, texte) {
      const element = typeof cible === "string" ? page.locator(cible).first() : cible;
      await partie.cliquer(element, { attendre: 200 });
      await element.pressSequentially(texte, { delay: 55 });
      await pause(400);
    },
    async defiler(pixels, pas = 8) {
      for (let i = 0; i < pas; i++) {
        await page.mouse.wheel(0, pixels / pas);
        await pause(45);
      }
      await pause(400);
    },
    /** Carton titre (page HTML locale). */
    async carton(titre, phrase, ms = 3200) {
      partie.finLegende();
      await page.goto(urlCarton("carton.html", { titre, phrase }));
      await pause(ms);
    },
    /**
     * Panneau sobre affiché sur l'origine de l'application (http://localhost:3000) : les appels fetch('/api/…') qu'il
     * contient partent vraiment vers l'API, par le même relais que l'application. Sert à montrer des réponses réelles
     * (401/403, flux d'agenda, journal du serveur, résultat des tests).
     */
    async panneau(titre, contenu) {
      partie.finLegende();
      await page.goto(`${APP}/api/gabarits`);
      await page.evaluate(
        ([t, c]) => {
          document.head.innerHTML = `<meta charset="utf-8"><style>
            body{margin:0;background:#fff;color:#12151C;font-family:"DejaVu Sans",system-ui,sans-serif}
            .p{max-width:1180px;margin:0 auto;padding:56px 32px}
            h1{font-size:30px;margin:0 0 6px} .sous{color:#667085;margin:0 0 28px;font-size:17px}
            pre{background:#0F172A;color:#E2E8F0;border-radius:12px;padding:20px 22px;font-size:15px;line-height:1.55;white-space:pre-wrap;word-break:break-all;margin:0 0 18px}
            .req{display:grid;grid-template-columns:130px 1fr 190px;gap:14px;align-items:center;padding:14px 0;border-bottom:1px solid #E5E7EB;font-size:18px;opacity:.25;transition:opacity .3s}
            .req.fait{opacity:1} .req code{font-size:16px} .st{font-weight:700;text-align:right}
            .st.k{color:#B91C1C} .st.o{color:#15803D} mark{background:#FEF3C7;color:inherit;border-radius:3px;padding:0 2px}
            pre mark{background:#854D0E;color:#FEF9C3}
          </style>`;
          document.body.innerHTML = `<div class="p"><h1>${t}</h1>${c}</div>`;
        },
        [titre, contenu]
      );
      await pause(600);
    },
    /** Ouvre une session dans le navigateur sans taper le mot de passe à l'écran. */
    async connecter(email) {
      const session = await jeton(email);
      // Page JSON de la même origine (relais de l'API) : l'application n'y tourne pas et ne peut pas réécrire la session.
      await page.goto(`${APP}/api/gabarits`);
      await page.evaluate((s) => {
        localStorage.setItem("parkandsee.session", JSON.stringify({ jeton: s.jeton, utilisateur: s.utilisateur }));
        localStorage.setItem("parkandsee.gabarit", "MOYEN");
      }, session);
      return session;
    },
    /** Termine l'enregistrement ; renvoie le fichier vidéo et les légendes. */
    async fin() {
      partie.finLegende();
      await pause(600);
      const duree = Date.now() - debut;
      await contexte.close();
      const video = await page.video().path();
      const resultat = { nom, video, legendes, duree };
      // Gardé sur disque : la vidéo peut être remontée sans retourner (node fabriquer.js --montage).
      writeFileSync(join(SORTIE, "brut", `${nom}.json`), JSON.stringify(resultat, null, 2));
      return resultat;
    },
  };
  return partie;
}

export function urlCarton(fichier, parametres = {}) {
  const url = pathToFileURL(join(RACINE, "cartons", fichier));
  Object.entries(parametres).forEach(([cle, valeur]) => url.searchParams.set(cle, valeur));
  return url.href;
}

// ---------- montage ----------

function horodatage(ms) {
  const h = String(Math.floor(ms / 3_600_000)).padStart(2, "0");
  const m = String(Math.floor((ms % 3_600_000) / 60_000)).padStart(2, "0");
  const s = String(Math.floor((ms % 60_000) / 1000)).padStart(2, "0");
  const c = String(Math.floor(ms % 1000)).padStart(3, "0");
  return `${h}:${m}:${s},${c}`;
}

export function dureeVideo(fichier) {
  return Number(execSync(`ffprobe -v error -show_entries format=duration -of csv=p=0 "${fichier}"`).toString().trim()) * 1000;
}

/** Assemble les parties dans l'ordre, incruste les légendes et produit le MP4 final. */
export function monter(parties, destination) {
  const dossier = join(SORTIE, "montage");
  mkdirSync(dossier, { recursive: true });
  let decalage = 0;
  const lignes = [];
  let n = 1;
  for (const partie of parties) {
    const duree = dureeVideo(partie.video);
    // L'enregistrement démarre un peu avant le chronomètre des légendes : on décale d'autant.
    const avance = Math.max(0, duree - partie.duree);
    for (const brute of partie.legendes) {
      const l = { ...brute, debut: brute.debut + avance, fin: brute.fin + avance };
      if (l.debut >= duree) continue;
      lignes.push(`${n++}\n${horodatage(decalage + l.debut)} --> ${horodatage(decalage + Math.min(l.fin, duree))}\n${l.texte}\n`);
    }
    decalage += duree;
  }
  const srt = join(RACINE, "legendes.srt");
  writeFileSync(srt, lignes.join("\n"));

  const liste = join(dossier, "parties.txt");
  writeFileSync(liste, parties.map((p) => `file '${p.video}'`).join("\n"));
  const style =
    "FontName=DejaVu Sans,FontSize=13,PrimaryColour=&H00FFFFFF,BackColour=&H99000000,BorderStyle=4,Outline=0,Shadow=0,MarginV=26";
  mkdirSync(dirname(destination), { recursive: true });
  execSync(
    `ffmpeg -y -hide_banner -loglevel error -f concat -safe 0 -i "${liste}" ` +
      `-vf "fps=30,scale=1920:1080:flags=lanczos,subtitles='${srt.replace(/'/g, "\\'")}':force_style='${style}'" ` +
      `-c:v libopenh264 -b:v 1800k -maxrate 2500k -bufsize 5000k -pix_fmt yuv420p -movflags +faststart -an "${destination}"`, // H.264 (OpenH264 : libx264 absent du ffmpeg de Fedora)
    { stdio: "inherit" }
  );
  return { srt, duree: decalage };
}

export function existe(fichier) {
  return existsSync(fichier);
}
