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
pour que la démo reste possible sans serveur. Un bandeau orange « Données de démonstration »
le signale alors à l'écran (`src/components/BandeauDemo.jsx`, réutilisable dans les autres écrans
avec `<BandeauDemo />`). Les erreurs 4xx du backend (ex. parking inconnu) ne basculent pas en démo.

## Écrans codés (US1 — Mélissa Tefit)

- `src/pages/CarteRecherche.jsx` — carte des parkings avec disponibilité, recherche, filtres (`/`)
- `src/pages/FichePlace.jsx` — plan de zone, choix d'une place, dimensions, tarif (`/fiche-place/:parkingId`)

Les deux écrans sont responsives : téléphone / tablette = maquettes (usage principal),
ordinateur (≥ 900 px) = liste des parkings à côté de la carte, plan à côté de la fiche place.
Le seuil est partagé dans `src/hooks/useEstBureau.js`, réutilisable dans les autres écrans.

## Écrans à coder par le reste de l'équipe

Voir `src/pages/README.md` : chaque fichier restant contient déjà le commentaire
de cadrage (User Story, API à créer, critères d'acceptation, prompt IA). Le
routeur (`src/App.jsx`) est déjà branché, donc le parcours complet fonctionnera
dès que chacun aura rempli son fichier.
