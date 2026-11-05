# Suivi de l'occupation dans le temps (US12, Jira SCRUM-27)

> En tant que gestionnaire, je souhaite suivre l'occupation des places dans le temps, afin d'anticiper la demande
> future.

Règles métier :

- Les données d'occupation sont **historisées à intervalle régulier** : un relevé par zone tous les quarts d'heure,
  pris par un traitement planifié du serveur, même si personne n'ouvre l'application.
- La consultation se **filtre par parking et par période**.

Critère d'acceptation (scénario « Consultation de l'évolution ») : étant donné que des données d'occupation ont été
historisées, quand le gestionnaire consulte le suivi d'un parking sur une période donnée, alors un graphique
d'évolution de l'occupation s'affiche.

## Parcours

1. Le gestionnaire se connecte (compte de démonstration `nathalie.roux@example.com`) : il arrive sur le tableau de bord
   de l'agent, avec un onglet de plus, « Occupation » : `/gestionnaire/occupation`.
2. Les filtres : parking (ou tous les parkings) et période (aujourd'hui, hier, 7 derniers jours par défaut, 30
   derniers jours, ou « Choisir les dates » avec deux champs du / au).
3. Trois chiffres clés sur la période : taux d'occupation moyen, pic d'occupation (avec le jour et l'heure du
   relevé), nombre de relevés.
4. Le graphique d'évolution du taux d'occupation, sur toute la période choisie. Le survol (ou le toucher, ou les
   flèches gauche / droite du clavier) affiche le détail d'un point : heure, taux, places prises sur les places en
   service, dont réservées. Le point le plus haut de la courbe et la dernière valeur sont annotés.
5. « Voir les données » : le tableau de tous les points, pour lire les valeurs sans le graphique.
6. **Historique d'une place** (un parking choisi) : le choix de la place, rangées par zone, puis son statut actuel,
   son taux d'occupation sur la période (part du temps en service où elle était occupée ou réservée), le nombre de
   stationnements et leur durée moyenne. La frise montre une ligne par jour, de 0 h à 24 h, colorée selon le
   statut ; le survol d'un segment en donne les heures. « Voir les changements » : le tableau des périodes.
   Sur plus de 31 jours, l'écran affiche à la place le message d'erreur du serveur.

Les filtres sont gardés dans l'adresse (`/gestionnaire/occupation?parkingId=1&periode=30j&placeId=3`) : un rechargement ou un
retour arrière retrouve la même vue. L'écran et l'API sont réservés aux gestionnaires ; l'onglet n'apparaît pas pour
un agent.

### Taux d'occupation

**Places occupées ou réservées, rapportées aux places en service** (les places hors service ne comptent pas) :
une place réservée n'est pas disponible pour un autre conducteur, c'est donc de la demande.

### Regroupement sur une longue période

Pour garder un graphique lisible (200 points au plus), les relevés sont regroupés par intervalles et chaque point en
donne la moyenne :

| Période | Un point par |
|---|---|
| 1 ou 2 jours | relevé (15 min) |
| 3 ou 4 jours | demi-heure |
| jusqu'à 8 jours | heure |
| jusqu'à 16 jours | 2 heures |
| jusqu'à 25 jours | 3 heures |
| jusqu'à 50 jours | 6 heures |
| jusqu'à 100 jours | 12 heures |
| au-delà (366 jours au plus) | jour |

Sur un intervalle, le point affiche le taux moyen ; la bulle et le tableau donnent aussi le taux le plus haut relevé
dans l'intervalle. Le **pic** des chiffres clés est toujours celui d'un relevé : il peut être plus haut que le plus
haut point de la courbe, qui est une moyenne.

## Historisation

`HistorisationOccupation` (traitement planifié) appelle `OccupationService.historiser` tous les quarts d'heure (h 00,
h 15, h 30, h 45 : propriété `parkandsee.occupation.historisation.cron`, par défaut `0 */15 * * * *`). Le passage
compte les places de chaque zone par statut à partir de `place.statut` (l'état en temps réel, voir
[modele-donnees-us1.md](modele-donnees-us1.md)) et enregistre un relevé par zone.

- Tous les relevés d'un passage ont la même date (à la minute) : on additionne les zones d'un parking instant par
  instant.
- Relancé à la même minute, le passage ne crée pas de doublon.
- Une erreur est journalisée sans arrêter le serveur : le graphique aura un trou, que la courbe montre (elle
  s'interrompt quand il manque plus de deux intervalles).
- Le traitement est activé avec les autres traitements planifiés (`ConfigurationTachesPlanifiees`) et coupé dans les
  tests, qui l'appellent avec l'heure voulue.

## Historique d'une place

Les relevés par zone ne disent pas quelle place était prise : chaque changement de `place.statut` est donc aussi
enregistré, avec son heure, dans `changement_statut_place`. Tout changement passe par
`OccupationService.changerStatut` (sans effet si la place a déjà ce statut) :

| Événement | Statut | Heure enregistrée |
|---|---|---|
| Paiement d'un stationnement (`PaiementService`) | Occupée | le paiement |
| Réservation (`ReservationService`) | Réservée | la réservation |
| Annulation d'une réservation | Libre | l'annulation |
| Expiration d'une réservation non honorée | Libre | la limite de présentation |

L'historique se lit en enchaînant les changements : le statut au début de la période est celui du dernier
changement d'avant ; s'il n'y en a pas, il est **inconnu** (avant la mise en place de l'historique) et ne compte
ni dans le temps en service ni dans le taux.

## Modèle de données : table `releve_occupation`

```mermaid
erDiagram
    ZONE ||--o{ RELEVE_OCCUPATION : "relevée"

    RELEVE_OCCUPATION {
        bigint id PK
        bigint zone_id FK
        datetime date_releve "à la minute"
        int places "total de la zone, hors service compris"
        int libres
        int occupees
        int reservees
        int hors_service
    }
```

- **Un relevé par zone** (et non par parking) : le détail par zone reste disponible pour une évolution future, et le
  parking s'obtient en additionnant ses zones.
- **Les nombres sont recopiés** : l'historique ne change pas si des places sont ajoutées ou retirées ensuite.
- Contrainte d'unicité (zone, date) ; index sur la date pour lire une période.

Table `changement_statut_place` : `id`, `place_id` (FK), `date_changement` (à la seconde), `statut` (le statut pris
par la place). Index sur (place, date) pour lire une période.
- Volume : 5 zones × 96 relevés par jour, soit environ 175 000 lignes par an pour le jeu de démonstration.

## API

Toutes les routes attendent l'en-tête `Authorization: Bearer <jeton>` de la session d'un gestionnaire.

### `GET /api/gestionnaire/occupation`

| Paramètre | Facultatif | Rôle |
|---|---|---|
| `parkingId` | oui | Le parking suivi ; sans lui, tous les parkings additionnés |
| `du` | oui | Premier jour, `AAAA-MM-JJ`, inclus |
| `au` | oui | Dernier jour, `AAAA-MM-JJ`, inclus |

Sans période : les 7 derniers jours, aujourd'hui compris. Avec une seule borne, la période fait 7 jours à partir
d'elle (ou jusqu'à elle).

```json
{
  "parkingId": 1,
  "parking": "Parking Gare Centrale",
  "du": "2026-10-19",
  "au": "2026-10-19",
  "pasMinutes": 15,
  "nombreReleves": 96,
  "tauxMoyen": 48.7,
  "pic": { "date": "2026-10-19T09:00:00", "taux": 91.4 },
  "points": [
    {
      "debut": "2026-10-19T09:00:00",
      "taux": 91.4,
      "tauxMax": 91.4,
      "places": 35.0,
      "libres": 3.0,
      "occupees": 30.0,
      "reservees": 2.0,
      "horsService": 0.0
    }
  ]
}
```

- `points` : du plus ancien au plus récent, seulement les intervalles qui ont des relevés. `debut` est le début de
  l'intervalle de `pasMinutes` minutes ; les nombres de places sont des moyennes à une décimale.
- `tauxMoyen` et `pic` sont `null` (et `points` vide) s'il n'y a aucun relevé sur la période.

### `GET /api/gestionnaire/places/{placeId}/historique`

Paramètres `du` et `au` facultatifs, avec les mêmes règles que ci-dessus, mais **31 jours au plus**. La période
s'arrête à l'heure actuelle.

```json
{
  "placeId": 3,
  "numero": "A03",
  "type": "STANDARD",
  "zone": "A",
  "niveau": 0,
  "parkingId": 1,
  "parking": "Parking Gare Centrale",
  "statutActuel": "OCCUPEE",
  "du": "2026-10-16",
  "au": "2026-10-22",
  "tauxOccupation": 42.5,
  "occupations": 23,
  "dureeMoyenneOccupationMinutes": 186,
  "periodes": [
    { "debut": "2026-10-16T00:00:00", "fin": "2026-10-16T08:41:38", "statut": "LIBRE", "minutes": 521 },
    { "debut": "2026-10-16T08:41:38", "fin": "2026-10-16T12:01:26", "statut": "OCCUPEE", "minutes": 199 }
  ]
}
```

- `periodes` : du plus ancien au plus récent, sans trou, de minuit le premier jour à minuit après le dernier (ou à
  maintenant). `statut` est `null` tant qu'il est inconnu.
- `tauxOccupation` : temps occupé ou réservé, rapporté au temps en service (hors service et inconnu exclus) ; `null`
  si la place n'a jamais été en service sur la période.
- `occupations` : nombre de périodes « occupée » ; leur durée moyenne est tronquée aux bornes de la période (`null`
  s'il n'y en a aucune).

### Erreurs

Toutes les erreurs ont la forme `{ "code": "…", "message": "…" }`.

| Statut | Code | Cas |
|---|---|---|
| 400 | `DATE_INVALIDE` | `du` ou `au` n'a pas le format `AAAA-MM-JJ` |
| 400 | `PERIODE_INVALIDE` | `du` est après `au` |
| 400 | `PERIODE_TROP_LONGUE` | Plus de 366 jours (31 pour une place) |
| 404 | `PARKING_INCONNU` | Parking inexistant |
| 404 | `PLACE_INCONNUE` | Place inexistante (historique d'une place) |
| 401 | `NON_AUTHENTIFIE` | Pas de session, ou session expirée |
| 403 | `ACCES_REFUSE` | Le compte connecté n'est pas gestionnaire |

## Données de test

La base en mémoire du profil `local` est recréée à chaque démarrage : l'historisation n'aurait rien à montrer.
`DonneesDeTestOccupation` simule donc **les 30 derniers jours**, un relevé par zone et par quart d'heure (environ
14 400 relevés, chargés en moins d'une seconde). Chaque parking suit un profil plausible :

- **Gare Centrale** : trajets domicile-travail, pleine de 8 h à 17 h en semaine, plus calme le week-end ;
- **Hôtel de Ville** : heures d'ouverture en semaine, creux à midi, marché le samedi matin ;
- **Cité Descartes** : cours en semaine, presque vide le week-end.

La demande progresse légèrement sur la période (+8 %), avec un peu de bruit (tirage fixe, la démo est reproductible).
Les relevés réels prennent ensuite le relais tous les quarts d'heure.

L'historique de chaque place est simulé en même temps (environ 14 600 changements) : à chaque quart d'heure, des
véhicules partent puis arrivent pour atteindre le taux de la zone, et les relevés sont comptés sur ces places, donc
les deux historiques concordent. Les places PMR, électriques et motos sont moins prises ; un véhicule reste en
moyenne plus longtemps à la gare qu'à l'hôtel de ville. Pour finir, chaque place rejoint son statut actuel :
l'historique se termine sur ce que montre le plan.

Compte de démonstration : `nathalie.roux@example.com`, même mot de passe que les autres comptes (voir
[authentification-us16.md](authentification-us16.md)).

## Limites connues

- Pas de prévision calculée : le gestionnaire anticipe à partir des tendances observées (jours de la semaine,
  heures de pointe, progression sur la période).
- Pas de détail par zone ni de comparaison de deux parkings sur le même graphique.
- Pas de purge des anciens relevés ni des anciens changements de statut.
- Rien ne libère une place à la fin d'un stationnement (pas de capteur de sortie dans cette phase) : dans
  l'historique d'une place, une occupation réelle dure jusqu'au changement suivant.

## Tests

`HistorisationOccupationTest` (historisation, SCRUM-66) : un relevé par zone avec le nombre de places de chaque
statut, sans doublon à la même minute ; zone sans place relevée à zéro ; passages successifs conservés ; relevé
planifié tous les quarts d'heure (h 00, h 15, h 30, h 45) ; une erreur ne bloque pas le passage suivant ; chaque
changement de statut d'une place enregistré (pas de doublon pour un statut inchangé), y compris depuis une
réservation, une annulation, un paiement et une expiration (à la limite de présentation).

`OccupationControllerTest` (consultation, SCRUM-67) : évolution d'un parking sur une journée (points, taux hors
places hors service, moyenne, pic) ; filtre par parking, sans parking (tous additionnés) et par période ;
regroupement par heure sur 7 jours et choix de l'intervalle sur 30 et 366 jours ; période sans relevé ; période par
défaut ; parking inconnu, date, période inversée ou trop longue ; accès refusé sans session, à un agent et à un
conducteur. Historique d'une place : périodes et chiffres d'une journée, statut inconnu avant le premier changement,
temps hors service exclu, période arrêtée à maintenant, place inconnue, période de plus de 31 jours, accès refusé à
un agent.
