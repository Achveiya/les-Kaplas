# Verbalisation d'un véhicule (US13)

L'agent de contrôle relève une infraction (dépassement de temps, absence de paiement ou de réservation,
stationnement gênant, place réservée occupée sans droit, autre motif). Une fois qu'il l'a validée, l'infraction est
**enregistrée dans notre base**, puis **envoyée à l'API de verbalisation à distance** (système de contravention de
l'État type ANTAI, ou prestataire de recouvrement).

> **L'API distante est factice.** Aucun service extérieur n'est appelé et aucun avis réel n'est émis : un simulateur
> répond à la place de l'API, comme les cartes de test du paiement (voir « Plaques de test »).

## Parcours

1. Depuis le résultat d'un contrôle en infraction, « Verbaliser ce véhicule » ouvre `/verbalisation?plaque=…&motif=…`.
   Le bouton « Verbaliser » de l'accueil de l'agent ouvre le même écran, avec la plaque saisie ou une plaque à saisir
   (par exemple pour un stationnement gênant).
2. **Plaque** : elle est contrôlée tout de suite. L'écran dit si le véhicule est en règle, en infraction ou inconnu,
   et signale une infraction déjà relevée aujourd'hui.
3. **Motif** : seuls les motifs possibles sont proposés, avec le montant de chacun. Un véhicule en règle ne peut pas
   être verbalisé pour dépassement de temps ni pour absence de paiement, mais il peut l'être pour stationnement gênant.
   Les motifs déjà verbalisés sont grisés.
4. **Lieu** : celui du stationnement du véhicule. Sans stationnement (ou « Le véhicule est garé ailleurs »), l'agent
   choisit le parking, la zone et, s'il la connaît, la place.
5. **Commentaire** : facultatif, obligatoire pour « Autre motif » (500 caractères au plus).
6. **Photo du véhicule (preuve)** : facultative. Sur téléphone, le champ ouvre l'appareil photo arrière. La photo
   est réduite dans le navigateur (1600 px, JPEG) avant l'envoi. Demandée par les enseignants : elle atteste
   l'infraction en cas de contestation.
7. **Récapitulatif** : plaque, motif, lieu, photo (jointe ou non), agent et montant. « Valider et transmettre »
   enregistre, transmet, puis joint la photo. Si seule la photo échoue, l'amende reste enregistrée et l'écran le dit.
8. **Résultat** (`/verbalisation-resultat?id=…`), avec la photo :

| Bandeau | Signification |
|---|---|
| Vert « Infraction transmise » | L'API a accepté l'avis ; son numéro est affiché |
| Orange « Transmission en attente » | L'API ne répond pas ; l'infraction est enregistrée et l'envoi sera retenté automatiquement. « Réessayer maintenant » relance tout de suite |
| Brun « Transmission en échec » | Toutes les tentatives automatiques ont échoué ; l'agent peut encore réessayer |
| Rouge « Refusée par le service distant » | L'API a refusé l'avis (ex. plaque inconnue) ; l'infraction reste enregistrée pour un gestionnaire |

Chaque ligne de l'historique (US14) affiche aussi le numéro d'avis ou l'état de la transmission, et « Voir la
photo » quand une photo est jointe.

## Enregistrement local et envoi à l'API distante

```mermaid
sequenceDiagram
    participant Agent as Écran de l'agent
    participant API as POST /api/infractions
    participant BD as Base de données
    participant Distante as API de verbalisation (simulée)
    participant Relance as Relance (toutes les minutes)

    Agent->>API: plaque, motif, lieu, commentaire
    API->>API: règles métier (motif possible, lieu, doublon)
    API->>BD: transaction 1 : infraction EN_ATTENTE
    API->>Distante: transaction 2 : envoi (référence PS-000042)
    alt avis accepté
        Distante-->>API: numéro d'avis
        API->>BD: TRANSMISE + numéro
    else avis refusé
        Distante-->>API: motif du refus
        API->>BD: REJETEE + motif
    else pas de réponse
        API->>BD: reste EN_ATTENTE (tentative 1)
        Relance->>Distante: nouvel envoi, même référence
    end
    API-->>Agent: 201 + infraction et état de la transmission
```

Choix de conception :

- **L'enregistrement local passe en premier, dans sa propre transaction.** Une API distante lente, en panne ou qui
  refuse l'avis ne fait jamais perdre l'infraction : elle est en base avant tout appel extérieur.
- **Relance automatique** (`RelanceTransmissions`) : toutes les minutes, les infractions `EN_ATTENTE` sont renvoyées,
  chacune dans sa transaction. Après 5 tentatives sans réponse, l'infraction passe en `ECHEC` et n'est plus relancée
  automatiquement ; un agent peut toujours la renvoyer (`POST /api/infractions/{id}/transmission`).
- **Idempotence** : chaque envoi porte la référence stable de l'infraction (`PS-000042`). Une infraction renvoyée
  après une coupure (l'API l'avait reçue mais la réponse s'est perdue) rend le même numéro d'avis, sans doublon.
- **Un refus n'est pas retenté** : des données refusées le seraient encore. L'infraction `REJETEE` attend un
  gestionnaire.
- **L'application ne dépend que d'une interface** (`ApiVerbalisationDistante`). Le simulateur
  (`SimulateurApiVerbalisation`) l'implémente aujourd'hui ; un client HTTP vers la vraie API la remplacera sans rien
  changer d'autre (voir « Brancher une vraie API »).
- **Le montant est fixé par le serveur** selon le motif (`BaremeAmendes`), jamais reçu du navigateur.
- **Aucune donnée personnelle du conducteur n'est envoyée** : plaque, motif, date, montant, lieu et matricule de
  l'agent. L'API distante retrouve elle-même le titulaire du certificat d'immatriculation.

## Règles métier

| Motif | Condition | Montant |
|---|---|---|
| `STATIONNEMENT_EXPIRE` (dépassement de temps) | Le véhicule a un stationnement expiré et aucun stationnement valide. Rattaché au stationnement expiré | 35 € |
| `AUCUN_STATIONNEMENT` (absence de paiement ou de réservation) | Aucun stationnement, ni valide ni expiré (sinon : « Dépassement de temps ») | 35 € |
| `STATIONNEMENT_GENANT` | Toujours possible, même si le stationnement est payé | 35 € |
| `PLACE_NON_AUTORISEE` | Toujours possible (place PMR, de recharge ou moto) | 135 € |
| `AUTRE` | Toujours possible ; commentaire obligatoire | 35 € |

Montants de démonstration, proches des montants français (forfait post-stationnement, amende pour une place
réservée). Ils se modifient dans `domain/BaremeAmendes.java`.

- **Lieu** : la place ou la zone indiquées par l'agent ; sinon la place du stationnement du véhicule. Sans l'un ni
  l'autre, la verbalisation est refusée (`LIEU_REQUIS`).
- **Plaque inconnue de l'application** : l'infraction est enregistrée sans véhicule rattaché (l'agent indique le lieu).
- **Doublons** : un stationnement expiré ne se verbalise qu'une fois ; pour les autres motifs, la même plaque ne peut
  pas être verbalisée deux fois pour le même motif en 30 minutes. Une infraction annulée ne compte pas.
- **L'heure du constat** est celle de la validation par le serveur.

## API

Toutes les routes attendent l'en-tête `Authorization: Bearer <jeton>` de la session d'un agent ou d'un gestionnaire
(401 sans session, 403 pour un compte conducteur). L'agent verbalisateur est celui de la session.

| Route | Rôle |
|---|---|
| `POST /api/infractions` | Verbalise : enregistre puis transmet ; `201` avec l'infraction |
| `GET /api/infractions/{id}` | Une infraction et l'état de sa transmission |
| `POST /api/infractions/{id}/transmission` | Renvoie tout de suite une infraction en attente ou en échec |
| `GET /api/infractions/bareme` | Le montant de chaque motif |
| `PUT /api/infractions/{id}/photo` | Joint la photo de preuve (multipart, champ `photo`) ; `204`. Une nouvelle photo remplace l'ancienne. `400` vide, `413` plus de 5 Mo, `415` pas JPEG/PNG/WebP (vérifié sur le contenu, pas seulement sur le type annoncé) |
| `GET /api/infractions/{id}/photo` | La photo ; `404` s'il n'y en a pas |

La photo est dans sa propre table (`photo_infraction`, colonne `bytea`) pour que l'historique ne charge pas les
images ; l'infraction porte seulement `photo: true/false`.

Corps de `POST /api/infractions` (seuls `plaque` et `motif` sont obligatoires) :

```json
{ "plaque": "EF-456-GH", "motif": "STATIONNEMENT_EXPIRE", "zoneId": null, "placeId": null, "commentaire": "Ticket expiré" }
```

Réponse (même format que l'historique, voir [infractions-us14.md](infractions-us14.md)) :

```json
{
  "id": 12,
  "immatriculation": "EF-456-GH",
  "typeVehicule": "UTILITAIRE",
  "motif": "STATIONNEMENT_EXPIRE",
  "statut": "EMISE",
  "dateInfraction": "2026-10-12T11:30:05",
  "montant": 35.00,
  "parking": "Parking Cité Descartes",
  "zone": "A",
  "place": "A15",
  "agent": "Sami D.",
  "statutTransmission": "TRANSMISE",
  "referenceExterne": "SIMU-AVIS-2026-000001",
  "messageTransmission": null,
  "tentativesTransmission": 1
}
```

`statutTransmission` : `EN_ATTENTE`, `TRANSMISE`, `REJETEE` ou `ECHEC`. `referenceExterne` est le numéro de l'avis de
contravention ; `messageTransmission` le motif du refus ou la dernière erreur.

### Erreurs

Toutes les erreurs ont la forme `{ "code": "…", "message": "…" }` ; aucune n'enregistre d'infraction.

| Statut | Code | Cas |
|---|---|---|
| 400 | `PLAQUE_INVALIDE` | La plaque n'a pas le format `AA-123-AA` |
| 400 | `MOTIF_REQUIS` / `MOTIF_INVALIDE` | Motif absent ou inconnu |
| 400 | `COMMENTAIRE_REQUIS` | Motif `AUTRE` sans commentaire |
| 400 | `COMMENTAIRE_TROP_LONG` | Plus de 500 caractères |
| 400 | `LIEU_REQUIS` | Véhicule sans stationnement, et ni zone ni place indiquée |
| 400 | `LIEU_INCOHERENT` | La place indiquée n'est pas dans la zone indiquée |
| 404 | `ZONE_INCONNUE` / `PLACE_INCONNUE` | Zone ou place inexistante |
| 409 | `VEHICULE_EN_REGLE` | Dépassement de temps ou absence de paiement pour un véhicule qui a un stationnement payé en cours |
| 409 | `MOTIF_INCOHERENT` | Dépassement de temps sans stationnement expiré, ou absence de paiement alors que le stationnement a expiré |
| 409 | `DEJA_VERBALISE` | Doublon (voir les règles) |
| 404 | `INFRACTION_INCONNUE` | `GET` ou renvoi d'une infraction inexistante |
| 409 | `DEJA_TRAITEE` | Renvoi d'une infraction déjà transmise ou refusée |

## Plaques de test

Avec le profil `local`, connecté en agent (`sami.durand@example.com`, voir
[authentification-us16.md](authentification-us16.md)) :

| Plaque | Pour essayer |
|---|---|
| `EF-456-GH` | Dépassement de temps : avis transmis (verbalisable une seule fois) |
| `JK-012-LM` | Absence de paiement : le lieu est à choisir |
| `GH-789-JK` | Véhicule en règle : seuls gênant, place réservée et autre sont possibles |
| `RJ-400-RJ` | Plaque inconnue, **refusée par l'API simulée** |
| `ER-500-ER` | Plaque inconnue, **API simulée indisponible** : reste en attente, relancée chaque minute, en échec après 5 essais |
| toute autre plaque | Avis accepté par l'API simulée |

## Configuration

Dans `backend/src/main/resources/application.properties` :

| Propriété | Défaut | Rôle |
|---|---|---|
| `parkandsee.verbalisation.tentatives-max` | `5` | Tentatives avant de passer en `ECHEC` |
| `parkandsee.taches-planifiees.active` | `true` | Tous les traitements planifiés, dont cette relance (coupés dans les tests) |
| `parkandsee.verbalisation.relance.delai-ms` | `60000` | Intervalle entre deux relances, et délai minimal avant de renvoyer une infraction |

## Brancher une vraie API

1. Écrire une classe qui implémente `ApiVerbalisationDistante` (par exemple avec le `RestClient` de Spring) : envoyer
   la `Demande` en JSON, avec la `referenceInterne` comme clé d'idempotence (en-tête `Idempotency-Key`).
2. Traduire les réponses : avis accepté → `Reponse.acceptee(numero)` ; données refusées (4xx) →
   `Reponse.refusee(motif)` ; coupure, délai dépassé ou 5xx → lever `ApiVerbalisationIndisponibleException`.
3. L'annoter `@Component` et retirer `@Component` du simulateur (ou les départager avec `@Profile`).

Rien d'autre ne change : enregistrement, relance, écrans et tests restent les mêmes.

## Limites connues

- L'API distante est simulée ; son état est en mémoire (numéros d'avis perdus au redémarrage du serveur).
- Pas de photo justificative ni de notification au conducteur.
- L'envoi à l'API se fait pendant une transaction : avec une vraie API, prévoir un délai d'attente court
  (quelques secondes) pour ne pas garder une connexion à la base trop longtemps.
- Le statut de l'amende (payée, contestée, annulée) n'est pas encore modifiable : ce sera le module gestionnaire.

## Tests

`VerbalisationControllerTest` (13 tests) : dépassement de temps verbalisé et avis transmis, rattaché au stationnement
et visible dans l'historique ; véhicule en règle refusé pour les motifs de paiement mais verbalisable pour
stationnement gênant ; motif incohérent ; véhicule sans stationnement ou inconnu avec le lieu indiqué ; doublons ;
montant fixé par le serveur et barème ; requêtes invalides sans rien enregistrer ; avis refusé par l'API ; API en
panne puis relance qui transmet ; passage en échec après le nombre maximal de tentatives puis renvoi manuel ; renvoi
immédiat par un agent ; idempotence du service distant ; accès réservé aux agents.
