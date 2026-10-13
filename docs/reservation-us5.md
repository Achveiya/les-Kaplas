# Réserver une place à l'avance (US5, SCRUM-25)

Le conducteur connecté réserve une place pour un créneau : la place lui est tenue jusqu'à son arrivée.

> **État d'avancement.** L'API de réservation (SCRUM-59) est faite. L'écran de réservation (SCRUM-60) et la
> libération automatique des réservations expirées (SCRUM-61) restent à faire : voir « Limites connues ».

## Règles

- **Compte obligatoire** : toutes les routes exigent la session du conducteur.
- **La place passe au statut « réservée »** dès la réservation. Elle n'est plus comptée comme libre par l'API de
  disponibilité, et aucun autre conducteur ne peut la réserver ni la payer.
- **Créneau** : l'heure d'arrivée est comprise entre maintenant et 24 heures plus tard ; la durée va de 30 minutes à
  24 heures.
- **Délai de présentation** : le conducteur est attendu jusqu'à 15 minutes après le début du créneau
  (`limitePresentation`). Passé ce délai, la réservation est expirée.
- **Se présenter** : le conducteur paie son stationnement sur la place réservée (`POST /api/paiements`, voir
  [paiement-us2.md](paiement-us2.md)) avec son compte. La réservation devient « honorée » et la place « occupée ».
- **Annulation** : possible tant que la réservation n'est ni utilisée ni expirée ; la place redevient libre.
- **Une réservation en cours par conducteur.**
- **La réservation est gratuite** : `montantEstime` est indicatif, le stationnement se paie à l'arrivée.

## API

En-tête `Authorization: Bearer <jeton>` sur toutes les routes (voir [authentification-us16.md](authentification-us16.md)).

| Route | Rôle | Réponses |
|---|---|---|
| `POST /api/reservations` | Réserve une place sur un créneau | 201, 400, 401, 404, 409 |
| `GET /api/reservations` | Les réservations du conducteur, de la plus récente à la plus ancienne | 200, 401 |
| `GET /api/reservations/{id}` | Une réservation du conducteur | 200, 401, 404 |
| `DELETE /api/reservations/{id}` | Annule la réservation | 200, 401, 404, 409 |

Requête de réservation (`debut` en heure locale, à la minute) :

```json
{ "placeId": 12, "debut": "2026-10-13T18:30", "dureeMinutes": 90 }
```

Réponse (201) : c'est la confirmation de la réservation.

```json
{
  "id": 4,
  "reference": "RES-7F3K9Q2M",
  "statut": "CONFIRMEE",
  "debut": "2026-10-13T18:30:00",
  "fin": "2026-10-13T20:00:00",
  "limitePresentation": "2026-10-13T18:45:00",
  "creeLe": "2026-10-13T17:02:11",
  "placeId": 12,
  "place": "A12",
  "zone": "A",
  "niveau": 0,
  "parkingId": 1,
  "parking": "Parking Gare Centrale",
  "adresse": "1 place de la Gare, Noisy-le-Grand",
  "tarifHoraire": 2.40,
  "montantEstime": 3.60,
  "immatriculation": "AB-123-CD",
  "stationnementId": null
}
```

`statut` : `CONFIRMEE`, `HONOREE` (le conducteur s'est présenté, `stationnementId` est renseigné), `ANNULEE` ou
`EXPIREE`.

### Erreurs

Toutes les erreurs ont la forme `{ "code": "…", "message": "…" }`.

| Statut | Code | Cas |
|---|---|---|
| 400 | `CRENEAU_INVALIDE` | Heure d'arrivée absente, mal formée, passée ou à plus de 24 heures ; durée hors limites |
| 400 | `PLACE_REQUISE` | `placeId` absent |
| 401 | `NON_AUTHENTIFIE` | Pas de session, ou session expirée |
| 404 | `PLACE_INCONNUE` | La place n'existe pas |
| 404 | `RESERVATION_INCONNUE` | La réservation n'existe pas, ou appartient à un autre conducteur |
| 409 | `PLACE_INDISPONIBLE` | La place est occupée, déjà réservée ou hors service |
| 409 | `RESERVATION_EN_COURS` | Le conducteur a déjà une réservation en cours |
| 409 | `RESERVATION_CLOTUREE` | Annulation d'une réservation déjà annulée, utilisée ou expirée |

## Pour brancher une notification (SCRUM-23)

- La confirmation est la réponse du `POST` : référence, créneau, place, parking et `limitePresentation`.
- Côté serveur, la réservation est créée dans `ReservationService.reserver` et annulée dans
  `ReservationService.annuler` : ce sont les deux endroits où déclencher un envoi.
- L'e-mail du conducteur se lit par `reservation.getUtilisateur().getEmail()` ; il n'est pas renvoyé par l'API.

## Limites connues

- **Pas encore de libération automatique** (SCRUM-61) : une réservation expirée est bien signalée `EXPIREE` et ne
  donne plus aucun droit, mais sa place reste « réservée » en base tant que le traitement planifié n'existe pas.
- **Pas encore d'écran** (SCRUM-60) : sur le plan, une place réservée apparaît comme une place non libre.
- **La place est bloquée dès la réservation**, pas seulement pendant le créneau : c'est pourquoi l'avance est
  limitée à 24 heures.
- **Véhicule** : comme pour le paiement, la réservation est enregistrée pour le véhicule de test `AB-123-CD`.
- La table `reservation` n'est pas encore dans le schéma de [modele-donnees-us1.md](modele-donnees-us1.md).

## Tests

`ReservationControllerTest` : réservation réussie et confirmation, place réservée retirée de la disponibilité et
refusée aux autres conducteurs, place déjà prise, créneau invalide, place inconnue, accès sans session, une seule
réservation en cours, réservations visibles par leur seul conducteur, annulation, paiement par le conducteur qui a
réservé, réservation expirée.
