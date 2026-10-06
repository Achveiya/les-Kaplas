# Plan du parking : le concept d'origine

Concept original d'Achveiya pour visualiser le plan d'un parking : des places colorées selon
leur état (vert = libre, rouge = occupée), cliquables, avec le compteur de places libres,
la navigation entre plusieurs parkings et les repères d'entrée et de sortie.

**Ce concept et son design sont intégrés dans l'application.** L'écran
`frontend/src/pages/ChoisirPlace.jsx` (bouton « Choisir » de la carte, US1 / US6) en reprend :

- la barre de navigation « ◄ Précédent / liste des parkings / Suivant ► » ;
- la route en pointillés et ses repères d'entrée (vert) et de sortie (rouge) ;
- les places vertes quand elles sont libres et rouges quand elles sont occupées ;
- le compteur « Places libres : x / y ».

Le tout est redessiné dans le style clair de l'application et branché sur les données réelles de l'API : une place libre s'y choisit d'un clic
avant de passer au paiement.

Ce dossier conserve le prototype Python qui a servi de point de départ.

## Lancer le prototype

Python 3 avec Tkinter, aucune dépendance à installer :

```bash
cd demo/plan-parking
python3 app.py
```

## Contenu

| Fichier | Rôle |
|---|---|
| `app.py` | La fenêtre du prototype : 3 parkings d'exemple, un clic sur une place change son état |
| `model.py` | Modèle Parking → Zone → Place avec les statuts libre / occupée / réservée |
| `main.py` | Le même modèle avec un affichage console de l'état du parking |

## Du prototype à l'application

| Dans le prototype | Dans l'application |
|---|---|
| Parkings et places créés en mémoire à chaque lancement | Données lues dans l'API : `GET /api/parkings/{id}/zones`, `GET /api/zones/{id}/places` |
| « Précédent / liste / Suivant » entre les parkings | Identique, avec en plus des onglets par niveau |
| Rectangles placés à la main | Grille placée d'après `positionX` / `positionY`, adaptée au téléphone, à la tablette et à l'ordinateur |
| Vert = libre, rouge = occupée | Identique, sans autre couleur : la place sélectionnée est d'un vert plus foncé, la place du conducteur porte l'étiquette « Vous » |
| Clic = bascule libre / occupée | Clic sur une place libre = sélection, puis paiement |
| Route et flèches d'entrée et de sortie | Identiques, en plus discret, au-dessus des places |
| « Places libres : 9 / 16 » | Identique, par niveau |

Les verts et rouges sont repris en teintes claires, avec un numéro foncé sur chaque place pour
qu'il reste lisible (contraste AA).
