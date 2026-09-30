# Park & See — Frontend (React)

## Démarrer

```bash
npm install
npm run dev
```

L'appli se lance sur http://localhost:3000.

Les appels `/api/...` sont relayés par Vite vers le backend sur `http://localhost:8080`
(voir `vite.config.js`, ce qui évite les erreurs CORS). Lancer le backend avant :
`cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=local` (voir `docs/modele-donnees-us1.md`).
**Si le backend n'est pas lancé, les écrans US1 (`/` et `/fiche-place/:id`)
affichent automatiquement des données de démonstration** (voir `src/api.js`)
pour que la démo reste possible sans serveur. Attention : le basculement est silencieux
(seul un avertissement apparaît dans la console du navigateur), donc pour tester avec les
vraies données, vérifier que le backend tourne bien.

## Écrans codés (US1 — Mélissa Tefit)

- `src/pages/CarteRecherche.jsx` — recherche + liste des parkings avec disponibilité (`/`)
- `src/pages/FichePlace.jsx` — plan de zone, choix d'une place, dimensions (`/fiche-place/:parkingId`)

## Écrans à coder par le reste de l'équipe

Voir `src/pages/README.md` : chaque fichier restant contient déjà le commentaire
de cadrage (User Story, API à créer, critères d'acceptation, prompt IA). Le
routeur (`src/App.jsx`) est déjà branché, donc le parcours complet fonctionnera
dès que chacun aura rempli son fichier.
