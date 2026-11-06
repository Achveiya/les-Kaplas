# Vidéo de démo (soutenance du 17/11)

La vidéo est tournée et montée automatiquement à partir de [scenario-video-park-and-see.md](scenario-video-park-and-see.md).
Résultat : `documents/demo/park-and-see-demo-soutenance.mp4` (1920×1080, H.264) et les sous-titres `video/legendes.srt`.

## Refaire la vidéo

Prérequis : Node 18+, Google Chrome, ffmpeg (avec libass et libvpx), un JDK 17+ pour le backend.

```bash
cd frontend && npm run dev          # dans un premier terminal : le frontend sur le port 3000
cd video && npm install             # une fois
npm run video                       # tests du backend, tournage des 7 parties, montage (≈ 10 min)
npm run video -- p3 p1              # ne tourner que certaines parties, pour les mettre au point (sans montage)
```

Le script relance lui-même le backend sur une base de démo neuve (port 8080) et l'arrête à la fin.

## Comment c'est fait

| Fichier | Rôle |
|---|---|
| `fabriquer.js` | Orchestration : tests (`./mvnw test`), serveur, photo de démo, tournage, montage |
| `lib.js` | Serveur, enregistrement Playwright, curseur et clics visibles, légendes chronométrées, montage ffmpeg |
| `parties/p0-…p6-*.js` | Une partie du scénario par fichier |
| `cartons/*.html` | Cartons titres, schéma animé des 3 blocs, carton RGPD, fin |
| `legendes.srt` | Sous-titres générés au tournage (horodatés sur la vidéo finale) |

- **Ordre de tournage** : la partie agent est tournée en premier (GH-221-KL n'est en « dépassement léger » que
  quelques minutes après le démarrage du serveur), « Sous le capot » après les parcours (leurs données sont alors en
  base). Le montage remet les parties dans l'ordre du scénario.
- **Aucun mot de passe tapé à l'écran** : les sessions sont ouvertes hors champ par l'API.
- **Tout est réel** : écrans, réponses de l'API, base H2, journal du serveur, sortie des tests. La photo du véhicule
  est un dessin de démonstration généré par le script.
- **ffmpeg de Playwright** : pour ne rien télécharger, `npm run video` lui donne le ffmpeg du système par un lien
  dans `sortie/navigateurs` (variable `PLAYWRIGHT_BROWSERS_PATH`).
- `sortie/` (vidéos brutes, journal du serveur, aperçus) n'est pas versionné.
