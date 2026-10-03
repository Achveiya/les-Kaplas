# Démo interactive du plan de parking

Démo réalisée par Achveiya pour visualiser le plan d'un parking : des places
colorées (vert = libre, rouge = occupée), cliquables, avec le compteur de
places libres et la navigation entre plusieurs parkings.

Elle sert de référence visuelle pour l'US6 « Consulter le plan du parking ».

## Lancer la démo

Python 3 avec Tkinter, aucune dépendance à installer :

```bash
cd demo/plan-parking
python3 app.py
```

## Contenu

| Fichier | Rôle |
|---|---|
| `app.py` | La fenêtre de démo : 3 parkings d'exemple, un clic sur une place change son état |
| `model.py` | Modèle Parking → Zone → Place avec les statuts libre / occupée / réservée |
| `main.py` | Le même modèle avec un affichage console de l'état du parking |

## Lien avec l'application

La démo est autonome : ses données sont créées en mémoire à chaque lancement et
elle n'est pas reliée au backend (Java / Spring Boot) ni au frontend (React).

Pour l'US6, l'écran `frontend/src/pages/PlanParking.jsx` reprendra le même
principe en lisant les vraies données :

- `GET /api/parkings/{id}/zones` : les zones et leur nombre de places libres
- `GET /api/zones/{id}/places` : les places avec `statut`, `positionX`, `positionY`
