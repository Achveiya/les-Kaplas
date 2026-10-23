# Historique des infractions par zone (US14)

L'agent de contrôle consulte les infractions (verbalisations) relevées dans les parkings, regroupées par zone, et
filtre la liste par zone, parking, période, motif ou plaque.

> **L'historique ne fait que lire.** Les infractions y arrivent par la verbalisation (US13, voir
> [verbalisation-us13.md](verbalisation-us13.md)), et par le jeu de données de test.

## Parcours

1. L'agent se connecte : il arrive sur son tableau de bord. L'onglet « Historique » mène à l'historique des
   infractions : `/controle-historique`.
2. Les filtres : parking, période (aujourd'hui, 7 jours, 30 jours par défaut, tout l'historique), motif et plaque.
3. « Par zone » : une carte par zone avec le nombre d'infractions sur la période et le détail par motif. Toucher une
   carte filtre la liste sur cette zone ; « Toutes les zones » retire ce filtre.
4. La liste, de la plus récente à la plus ancienne, 20 par 20 (« Afficher plus ») : heure et date, plaque, motif,
   commentaire, zone et place, parking, type de véhicule, agent, statut, montant et numéro d'avis (ou état de
   l'envoi au service de verbalisation à distance).

Les filtres sont gardés dans l'adresse (`/controle-historique?zoneId=3&periode=7j`) : un rechargement ou un retour
arrière retrouve la même vue. L'écran est réservé aux agents et aux gestionnaires, comme le contrôle.

## Modèle de données : table `infraction`

```mermaid
erDiagram
    ZONE ||--o{ INFRACTION : "concerne"
    PLACE |o--o{ INFRACTION : "concerne"
    VEHICULE |o--o{ INFRACTION : "concerne"
    STATIONNEMENT |o--o{ INFRACTION : "contrôlé"
    UTILISATEUR ||--o{ INFRACTION : "relève (agent)"

    INFRACTION {
        bigint id PK
        string immatriculation "plaque relevée, AA-123-AA"
        bigint vehicule_id FK "null si la plaque n'est pas connue"
        bigint zone_id FK "obligatoire"
        bigint place_id FK "facultatif"
        bigint stationnement_id FK "stationnement contrôlé, facultatif"
        bigint agent_id FK "agent verbalisateur"
        enum motif "STATIONNEMENT_EXPIRE, AUCUN_STATIONNEMENT, STATIONNEMENT_GENANT, PLACE_NON_AUTORISEE, AUTRE"
        datetime date_infraction "horodatage du constat"
        decimal montant "amende, fixée par le serveur selon le motif"
        enum statut "EMISE, PAYEE, CONTESTEE, ANNULEE"
        string commentaire "500 caractères au plus"
        enum statut_transmission "EN_ATTENTE, TRANSMISE, REJETEE, ECHEC (US13)"
        string reference_externe "numéro d'avis rendu par l'API distante"
        int tentatives_transmission
        datetime derniere_tentative
        string message_transmission "motif du refus ou dernière erreur"
    }
```

Choix de conception :

- **La zone est portée par l'infraction**, et pas seulement déduite de la place : l'historique d'une zone se lit
  sans jointure, et une infraction reste rattachée à sa zone même quand la place n'est pas identifiée.
- **La plaque est recopiée** (`immatriculation`) en plus du lien vers le véhicule : le constat garde la plaque telle
  qu'elle a été relevée, même si le véhicule est modifié ensuite ou n'est pas connu de l'application.
- **Les motifs reprennent ceux du contrôle** (`STATIONNEMENT_EXPIRE`, `AUCUN_STATIONNEMENT`, voir
  [controle-us10.md](controle-us10.md)) : une verbalisation faite depuis l'écran de résultat garde le même motif.
  `STATIONNEMENT_GENANT` couvre le stationnement hors emplacement, `PLACE_NON_AUTORISEE` les places PMR, électriques
  ou moto, `AUTRE` se précise dans le commentaire.
- **Le statut** prépare la gestion des contestations par le gestionnaire (module administrateur).
- **Index** :

| Index | Colonnes | Sert à |
|---|---|---|
| `idx_infraction_zone_date` | `zone_id, date_infraction` | Historique d'une zone, trié par date |
| `idx_infraction_date` | `date_infraction` | Historique de toutes les zones, trié par date |
| `idx_infraction_immatriculation` | `immatriculation` | Infractions d'un véhicule (filtre par plaque, doublons) |
| `idx_infraction_transmission` | `statut_transmission, derniere_tentative` | Infractions à renvoyer à l'API distante (US13) |

- **Pas de requête par ligne** : une page de la liste se lit en une requête (zone, parking, place, véhicule et agent
  sont chargés avec l'infraction), plus une requête de comptage. Le regroupement par zone est une seule requête
  `GROUP BY zone, motif`, plus la liste des zones.

Comme les autres tables, `infraction` est créée par Hibernate à partir de l'entité (`domain/Infraction.java`).

## API

Toutes les routes attendent l'en-tête `Authorization: Bearer <jeton>` de la session d'un agent ou d'un gestionnaire.

| Route | Rôle |
|---|---|
| `GET /api/infractions` | L'historique, de la plus récente à la plus ancienne, par pages |
| `GET /api/infractions/par-zone` | Le nombre d'infractions de chaque zone sur la période, détaillé par motif |

### `GET /api/infractions`

| Paramètre | Rôle |
|---|---|
| `zoneId` | Une zone |
| `parkingId` | Les zones d'un parking |
| `motif` | `STATIONNEMENT_EXPIRE`, `AUCUN_STATIONNEMENT`, `STATIONNEMENT_GENANT`, `PLACE_NON_AUTORISEE` ou `AUTRE` (minuscules acceptées) |
| `du`, `au` | Jours `AAAA-MM-JJ`, inclus tous les deux |
| `plaque` | Une plaque, lue comme au contrôle (`ab123cd` est lu `AB-123-CD`) |
| `page`, `taille` | Page à partir de 0 ; 20 infractions par défaut, 100 au plus |

Tous les paramètres sont facultatifs et se cumulent.

```json
{
  "infractions": [
    {
      "id": 1,
      "immatriculation": "EF-456-GH",
      "typeVehicule": "UTILITAIRE",
      "motif": "STATIONNEMENT_EXPIRE",
      "statut": "EMISE",
      "dateInfraction": "2026-10-12T09:05:00",
      "montant": 35.00,
      "parkingId": 3,
      "parking": "Parking Cité Descartes",
      "zoneId": 4,
      "zone": "A",
      "zoneNom": "Niveau 0 - Zone A",
      "niveau": 0,
      "place": "A15",
      "agent": "Sami D.",
      "commentaire": null,
      "statutTransmission": "TRANSMISE",
      "referenceExterne": "SIMU-AVIS-2026-000001",
      "messageTransmission": null,
      "tentativesTransmission": 1
    }
  ],
  "page": 0,
  "taille": 20,
  "total": 11,
  "totalPages": 1
}
```

- `typeVehicule` est null si la plaque n'est pas connue de l'application ; `place` est null si elle n'a pas été
  relevée.
- `agent` n'affiche que le prénom et l'initiale du nom.

### `GET /api/infractions/par-zone`

Paramètres facultatifs : `parkingId`, `du`, `au`. Toutes les zones (ou celles du parking) sont renvoyées, triées par
parking, niveau et code, y compris celles sans infraction (`total` à 0). `parMotif` ne contient que les motifs
présents.

```json
[
  {
    "zoneId": 1,
    "zone": "A",
    "zoneNom": "Niveau 0 - Zone A",
    "niveau": 0,
    "parkingId": 1,
    "parking": "Parking Gare Centrale",
    "total": 4,
    "parMotif": { "STATIONNEMENT_EXPIRE": 1, "AUCUN_STATIONNEMENT": 2, "PLACE_NON_AUTORISEE": 1 },
    "derniereInfraction": "2026-10-12T07:15:00"
  }
]
```

### Erreurs

Toutes les erreurs ont la forme `{ "code": "…", "message": "…" }`.

| Statut | Code | Cas |
|---|---|---|
| 400 | `MOTIF_INVALIDE` | Motif inconnu |
| 400 | `DATE_INVALIDE` | `du` ou `au` n'a pas le format `AAAA-MM-JJ` |
| 400 | `PERIODE_INVALIDE` | `du` est après `au` |
| 400 | `PLAQUE_INVALIDE` | La plaque n'a pas le format `AA-123-AA` |
| 400 | `PAGINATION_INVALIDE` | `page` négative, ou `taille` hors de 1 à 100 |
| 404 | `ZONE_INCONNUE` / `PARKING_INCONNU` | Zone ou parking inexistant |
| 401 | `NON_AUTHENTIFIE` | Pas de session, ou session expirée |
| 403 | `ACCES_REFUSE` | Le compte connecté n'est ni agent ni gestionnaire |

## Données de test

Avec le profil `local`, 11 infractions relevées par l'agent `sami.durand@example.com` sur les 40 derniers jours,
dans les 5 zones des 3 parkings, avec tous les motifs et tous les statuts, toutes déjà transmises. Par exemple
`PQ-234-RS` (stationnement gênant, Cité Descartes zone A, il y a 40 minutes) et `ST-456-UV` (il y a 40 jours :
visible seulement avec « Tout l'historique »). `EF-456-GH` n'est pas encore verbalisé : il sert à essayer l'US13.

Le tableau de bord analytique (US13 du Jira, [tableau-de-bord-analytique.md](tableau-de-bord-analytique.md)) ajoute
une cinquantaine d'infractions plus anciennes (plaques en `W`, toutes avant aujourd'hui) : elles apparaissent aussi
dans l'historique, mais pas dans les infractions du jour de l'accueil de l'agent.

## Limites connues

- Le statut d'une amende (payée, contestée, annulée) n'est pas modifiable tant que le module gestionnaire n'est pas
  codé.
- Pas de photo justificative.
- L'agent voit les infractions de toutes les zones ; il n'y a pas encore d'affectation d'un agent à des zones.

## Tests

`InfractionControllerTest` : liste triée de la plus récente à la plus ancienne avec zone, place, véhicule et agent ;
filtre par zone ; filtres par parking, motif, plaque et période, et leur cumul ; pagination ; regroupement par zone
avec le détail par motif et les zones sans infraction ; filtres invalides (zone ou parking inconnu, motif, date,
période, plaque, taille de page) ; accès refusé sans session ou à un conducteur ; la consultation ne modifie rien.
