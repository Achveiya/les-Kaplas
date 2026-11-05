# US1 – Localiser une place : modèle de données et API de disponibilité

> Schéma à présenter au Daily avant de le figer. Il couvre les besoins des autres US du Sprint 1
> (dimensions US3, plan US6, badge US10, compte US16, fin prévue US4/US17, paiements US2).

## Modèle de données

```mermaid
erDiagram
    PARKING ||--o{ ZONE : contient
    ZONE ||--o{ PLACE : contient
    UTILISATEUR ||--o{ VEHICULE : possede
    VEHICULE ||--o{ STATIONNEMENT : "stationne"
    PLACE ||--o{ STATIONNEMENT : accueille
    UTILISATEUR |o--o{ STATIONNEMENT : demarre
    STATIONNEMENT ||--o{ PAIEMENT : "est payé par"
    UTILISATEUR |o--o{ PAIEMENT : paie
    UTILISATEUR ||--o{ SESSION_UTILISATEUR : ouvre
    ZONE ||--o{ INFRACTION : concerne
    PLACE |o--o{ INFRACTION : concerne
    VEHICULE |o--o{ INFRACTION : concerne
    STATIONNEMENT |o--o{ INFRACTION : "contrôlé"
    UTILISATEUR ||--o{ INFRACTION : "relève (agent)"

    PARKING {
        bigint id PK
        string nom
        string adresse
        double latitude
        double longitude
        decimal tarif_horaire "en attendant US20"
    }
    ZONE {
        bigint id PK
        bigint parking_id FK
        string code "A, B... unique par parking"
        string nom
        int niveau "0, -1... (US6)"
    }
    PLACE {
        bigint id PK
        bigint zone_id FK
        string numero "unique par zone"
        enum type "STANDARD, PMR, ELECTRIQUE, MOTO"
        enum statut "LIBRE, OCCUPEE, RESERVEE, HORS_SERVICE"
        double longueur "m (US3)"
        double largeur "m (US3)"
        double hauteur_max "m, null = sans limite"
        int position_x "plan (US6)"
        int position_y "plan (US6)"
    }
    UTILISATEUR {
        bigint id PK
        string nom
        string prenom
        string email UK
        string mot_de_passe_hash "BCrypt (US16)"
        enum role "CONDUCTEUR, AGENT, GESTIONNAIRE"
        string numero_badge UK "US10"
        datetime date_creation
    }
    VEHICULE {
        bigint id PK
        string immatriculation UK
        enum type "VOITURE, MOTO, UTILITAIRE"
        double longueur "gabarit (US3)"
        double largeur
        double hauteur
        bigint proprietaire_id FK "nullable"
    }
    STATIONNEMENT {
        bigint id PK
        bigint vehicule_id FK
        bigint place_id FK
        bigint utilisateur_id FK "conducteur connecté, null sans compte"
        datetime debut
        datetime fin_prevue "alerte US4, prolongée par US17"
        datetime fin_reelle
        enum statut "EN_COURS, TERMINE"
    }
    PAIEMENT {
        bigint id PK
        bigint stationnement_id FK
        decimal montant
        datetime date_paiement
        enum moyen "CB, APPLE_PAY"
        enum statut "EN_ATTENTE, VALIDE, REFUSE"
        string reference_transaction "SIMU-... (paiement simulé)"
        enum type "INITIAL, PROLONGATION"
        datetime periode_debut "début de la période payée"
        datetime periode_fin "fin de la période payée"
        bigint utilisateur_id FK "conducteur connecté, null sans compte"
    }
    SESSION_UTILISATEUR {
        bigint id PK
        string jeton_hash UK "SHA-256 du jeton de session"
        bigint utilisateur_id FK
        datetime cree_le
        datetime expire_le "7 jours après la connexion"
    }
    INFRACTION {
        bigint id PK
        string immatriculation "plaque relevée"
        bigint vehicule_id FK "null si plaque inconnue"
        bigint zone_id FK "historique par zone (US14)"
        bigint place_id FK "facultatif"
        bigint stationnement_id FK "facultatif"
        bigint agent_id FK
        enum motif "STATIONNEMENT_EXPIRE, AUCUN_STATIONNEMENT, STATIONNEMENT_GENANT, PLACE_NON_AUTORISEE, AUTRE"
        datetime date_infraction
        decimal montant
        enum statut "EMISE, PAYEE, CONTESTEE, ANNULEE"
        string commentaire
        enum statut_transmission "EN_ATTENTE, TRANSMISE, REJETEE, ECHEC (US13)"
        string reference_externe "numéro d'avis"
        int tentatives_transmission
        datetime derniere_tentative
        string message_transmission
    }
```

Choix à valider en équipe :

- **Disponibilité = `place.statut`** : c'est l'état temps réel lu par l'API. Il doit être mis à jour à chaque entrée
  ou sortie de véhicule (capteur, début ou fin de stationnement). L'historique d'occupation est relevé tous les quarts d'heure dans `releve_occupation` (US12, voir
  [occupation-us12.md](occupation-us12.md)).
- **Plusieurs paiements par stationnement** : le paiement initial (US2), puis un paiement par prolongation (US17).
  Chaque paiement garde son `type` et la période qu'il a payée : pour une prolongation, de l'ancienne à la
  nouvelle fin du stationnement.
- **Compte facultatif (US16)** : `utilisateur_id` est renseigné sur le stationnement et sur le paiement quand le
  conducteur est connecté, et reste vide pour un paiement sans compte. Voir
  [authentification-us16.md](authentification-us16.md).
- **Sessions** : seule l'empreinte du jeton est enregistrée, jamais le jeton lui-même.
- **Tarif unique par parking** pour le Sprint 1 ; les tarifs par zone et par plage horaire relèvent de US20.
- **Infractions (US14)** : la zone est portée par l'infraction pour lire l'historique d'une zone sans jointure ;
  détail et index dans [infractions-us14.md](infractions-us14.md). Chaque infraction garde l'état de son envoi à
  l'API de verbalisation à distance (US13, [verbalisation-us13.md](verbalisation-us13.md)).
- **Réservation (US5, Sprint 2)** : le statut `RESERVEE` existe déjà, mais l'entité `Reservation` viendra avec US5.

Le code se trouve dans `backend/src/main/java/fr/kaplas/parkandsee/domain/`. Le schéma est généré par Hibernate (`ddl-auto`).

## API de disponibilité

| Méthode | URL | Rôle |
|---|---|---|
| GET | `/api/parkings?lat=&lon=&type=` | Parkings avec `tarifHoraire`, `nbPlaces` / `nbPlacesLibres`. Si `lat` et `lon` sont fournis, ajoute `distanceMetres` et trie du plus proche au plus loin. Avec `type` (`PMR`, `ELECTRIQUE`...), seules les places de ce type sont comptées |
| GET | `/api/parkings/{parkingId}` | Un parking (nom, adresse, tarif horaire, places libres) |
| GET | `/api/parkings/{parkingId}/zones` | Zones du parking (triées par niveau) avec leurs places libres |
| GET | `/api/zones/{zoneId}/places?statut=LIBRE&gabarit=MOYEN` | Places de la zone (numéro, type, statut, dimensions, position). `statut` et `gabarit` sont facultatifs. `compatibilite` dit si la place est adaptée au gabarit choisi, ou à défaut au véhicule du conducteur (US3) |
| GET | `/api/gabarits` | Les gabarits de véhicule à choisir, avec des modèles d'exemple et leurs dimensions types |
| GET | `/api/vehicule` | Le véhicule du conducteur et son gabarit en mètres (US3) ; `404` s'il n'est pas connu |

### Dimensions de la place et véhicule (US3, SCRUM-9)

Chaque place renvoie `longueur`, `largeur` et `hauteurMax` (en mètres), et `compatibilite` :

| Valeur | Cas |
|---|---|
| `ADAPTEE` | La place est au moins aussi longue et aussi large que le véhicule, et sa hauteur maximale le laisse passer |
| `TROP_COURTE` / `TROP_ETROITE` / `TROP_BASSE` | La place est trop petite, avec la raison |
| `null` | Les dimensions du véhicule (ou de la place) ne sont pas renseignées : rien n'est affirmé |

Le véhicule comparé est le véhicule de test (`AB-123-CD`, 4,20 × 1,80 × 1,50 m), utilisé pour tous les
stationnements tant que les comptes n'ont pas leurs véhicules. Dans les données de test, la cinquième place de
chaque zone est une place moto (2,20 × 1,20 m), trop petite pour lui.

### Gabarit du véhicule

Comme sur Zenpark ou Onepark, le conducteur choisit le gabarit de son véhicule avant de chercher une place
(« Votre véhicule » sur la carte et sur le plan des places) : il reconnaît son modèle, il n'a pas à connaître ses
dimensions, et ça marche aussi sans compte. Le choix est retenu dans le navigateur (« Moyen » par défaut). Le plan
des places envoie `gabarit=…` et chaque place est comparée à ses dimensions types (enum `GabaritVehicule`) :

| Gabarit | Exemples | Longueur × largeur × hauteur |
|---|---|---|
| `PETIT` | Polo, Twingo, Yaris | 4,10 × 1,75 × 1,55 m |
| `MOYEN` | Clio, 208, Golf | 4,30 × 1,80 × 1,55 m |
| `GRAND` | 3008, 5008, Model 3 | 4,75 × 1,90 × 1,70 m |
| `TRES_GRAND` | Model Y, Cayenne, X5 | 4,95 × 2,00 × 1,80 m |
| `TRES_HAUT` | Trafic, Transit, Master | 4,99 × 2,00 × 2,50 m |
| `MOTO` | Moto, scooter | 2,20 × 0,90 × 1,40 m |

Exemple : un utilitaire « Très haut » est `TROP_BASSE` sur toutes les places du parking Gare Centrale (hauteur
limitée à 2,10 m et 1,90 m) ; une moto est `ADAPTEE` sur une place moto.

Erreurs : `404` si le parking ou la zone n'existe pas, `400` si le statut, le type ou le gabarit est invalide.

Exemple de réponse de `GET /api/zones/1/places?statut=LIBRE` :

```json
[
  {"id":1,"numero":"A01","type":"PMR","statut":"LIBRE","longueur":5.0,"largeur":3.3,"hauteurMax":2.1,"positionX":0,"positionY":0}
]
```

## Lancer en local (sans PostgreSQL)

```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Ce profil utilise une base H2 en mémoire et charge un jeu de données de test : 3 parkings, 5 zones, 76 places,
1 conducteur, 1 agent, 4 véhicules, 3 stationnements et 11 infractions (US14). La console H2 est disponible sur `http://localhost:8080/h2-console`
(JDBC URL `jdbc:h2:mem:parkandsee`).

Pour utiliser PostgreSQL avec les mêmes données : créer la base `parkandsee_db`, puis lancer avec le profil `seed`
(identifiants surchargeables via `DB_URL`, `DB_USER`, `DB_PASSWORD`).
