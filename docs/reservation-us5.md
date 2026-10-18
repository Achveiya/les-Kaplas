# Réserver une place à l'avance (US5, SCRUM-25)

Le conducteur connecté réserve une place pour un créneau : la place lui est tenue jusqu'à son arrivée.

> **État d'avancement.** L'API (SCRUM-59), les écrans (SCRUM-60) et l'expiration automatique (SCRUM-61) sont faits.
> La confirmation par e-mail relève de SCRUM-23.

## Parcours à l'écran

1. **Choisir une place** (`/choisir-place?parkingId=1`) : sur la fiche d'une place libre, « Réserver cette place »
   à côté de « Choisir cette place ». Sans compte, l'application passe par la connexion puis revient ici.
2. **Réserver une place** (`/reservation?placeId=12`) : l'heure d'arrivée (maintenant, dans 30 min, 1 h, 2 h, 4 h,
   ou une heure précise) et la durée (30 min, 1 h, 2 h, 4 h, ou une autre durée). L'écran rappelle l'heure limite
   de présentation, puis affiche un récapitulatif avec le montant estimé avant « Confirmer la réservation ».
3. **Ma réservation** (`/reservation-detail?id=4`) : la référence `RES-…`, le temps qu'il reste pour se présenter,
   « Je suis arrivé : payer ma place » et « Annuler ma réservation » (avec une demande de confirmation).
4. **Payer à l'arrivée** : l'écran de paiement habituel, qui rappelle « Place réservée pour vous ». Le paiement
   accepté démarre le stationnement et la réservation devient « utilisée ».
5. **Mon compte** : un rappel « Réservation en cours » sur l'accueil du compte, et la rubrique « Mes réservations »
   (`/mon-compte?vue=reservations`) avec l'état de chacune : en cours, utilisée, annulée, expirée.
6. **Expiration** : si le conducteur ne s'est pas présenté, un bandeau « Votre réservation a expiré » apparaît sur
   l'accueil de « Mon compte » et dans « Mes réservations » pendant 24 h, avec « Réserver à nouveau ». Il se ferme
   d'une croix. Si le conducteur a autorisé les notifications du navigateur (demandées par l'alerte de fin de
   stationnement), il en reçoit aussi une, une seule fois.

Sur le plan, la place réservée par le conducteur porte l'étiquette « Réservée » ; pour les autres conducteurs,
c'est une place non libre.

| Situation | Ce que voit le conducteur |
|---|---|
| Heure d'arrivée passée, à plus de 24 h, ou absente | Message sous le formulaire, avant tout envoi |
| Place prise par un autre pendant la saisie | « Cette place vient d'être prise par un autre conducteur », avec le retour au plan |
| Déjà une réservation en cours | Le rappel de cette réservation, avec le lien pour la voir ou l'annuler |
| Session expirée | Retour à la connexion, puis à la réservation en cours de saisie |
| Compte agent | « Réservation réservée aux conducteurs » |
| Serveur injoignable | Message et bouton « Réessayer » |

## Règles

- **Compte conducteur obligatoire** : toutes les routes exigent une session ; un compte agent ou gestionnaire ne
  peut pas réserver (403).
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
| `POST /api/reservations` | Réserve une place sur un créneau | 201, 400, 401, 403, 404, 409 |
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
| 403 | `RESERVE_AUX_CONDUCTEURS` | Le compte connecté est un compte agent ou gestionnaire |
| 404 | `PLACE_INCONNUE` | La place n'existe pas |
| 404 | `RESERVATION_INCONNUE` | La réservation n'existe pas, ou appartient à un autre conducteur |
| 409 | `PLACE_INDISPONIBLE` | La place est occupée, déjà réservée ou hors service |
| 409 | `RESERVATION_EN_COURS` | Le conducteur a déjà une réservation en cours |
| 409 | `RESERVATION_CLOTUREE` | Annulation d'une réservation déjà annulée, utilisée ou expirée |

## Expiration automatique (SCRUM-61)

Le traitement planifié `ExpirationReservations` passe toutes les minutes, que l'application soit ouverte ou non :

1. Il cherche les réservations confirmées dont la limite de présentation est atteinte (au plus 100 par passage, les
   plus anciennes d'abord).
2. Pour chacune, dans sa propre transaction : il verrouille la place, relit la réservation, la passe à « expirée »
   (`clotureeLe` = limite de présentation) et remet la place à « libre » si elle est encore « réservée ».
3. La place est aussitôt de nouveau proposée par l'API de disponibilité, et peut être payée ou réservée.

Garanties :

- **Jamais touchées** : une réservation utilisée, annulée ou déjà expirée, et une réservation dont la limite n'est pas
  atteinte. À la limite exacte, la réservation est expirée.
- **Idempotent** : relancé, le traitement ne refait rien.
- **Pas de course avec le paiement** : réserver, annuler, payer et expirer verrouillent la place avant d'agir. Si le
  conducteur paie juste avant la limite, sa réservation est utilisée et le traitement n'y touche pas ; si le
  traitement passe avant, la place est libre et le paiement se fait comme pour une place libre.
- **Entre deux passages** (une minute au plus), l'API donne déjà la réservation comme `EXPIREE` et elle ne donne plus
  aucun droit : seule la libération de la place attend le passage suivant.

Configuration (`application.properties`) :

| Propriété | Défaut | Rôle |
|---|---|---|
| `parkandsee.taches-planifiees.active` | `true` | Active tous les traitements planifiés du serveur (coupés dans les tests) |
| `parkandsee.reservation.expiration.delai-ms` | `60000` | Intervalle entre deux passages, en millisecondes |

## Pour brancher une notification (SCRUM-23)

- La confirmation est la réponse du `POST` : référence, créneau, place, parking et `limitePresentation`.
- Côté serveur, la réservation est créée dans `ReservationService.reserver` et annulée dans
  `ReservationService.annuler` : ce sont les deux endroits où déclencher un envoi.
- L'expiration se fait dans `ReservationService.expirer` : c'est le troisième endroit où prévenir le conducteur.
- L'e-mail du conducteur se lit par `reservation.getUtilisateur().getEmail()` ; il n'est pas renvoyé par l'API.

## Limites connues

- **Pas d'e-mail** (SCRUM-23) : un conducteur qui n'ouvre pas l'application n'est pas prévenu de l'expiration ;
  le bandeau et la notification du navigateur ne s'affichent qu'à sa prochaine visite.
- **Le rappel fermé** est mémorisé dans le navigateur : sur un autre appareil, il réapparaît (pendant 24 h).
- **Durées du paiement** : l'écran de paiement propose 30 min, 1 h, 2 h ou 3 h. La durée du créneau y est
  présélectionnée ; si elle n'en fait pas partie, c'est la plus proche (3 h pour un créneau de 4 h ou plus), et le
  conducteur peut la changer avant de payer.
- **La place est bloquée dès la réservation**, pas seulement pendant le créneau : c'est pourquoi l'avance est
  limitée à 24 heures.
- **Véhicule** : comme pour le paiement, la réservation est enregistrée pour le véhicule de test `AB-123-CD`.
- La table `reservation` n'est pas encore dans le schéma de [modele-donnees-us1.md](modele-donnees-us1.md).

## Données de démonstration

Avec le profil `local`, la conductrice de test a deux réservations passées (une annulée, une expirée) pour que
« Mes réservations » ne soit pas vide. Elle n'a aucune réservation en cours : celle de la démonstration se fait à
l'écran. Ces données sont chargées par `DonneesDeTestReservations.java`.

## Tests

Les écrans n'ont pas de tests automatisés (le projet n'a pas d'outil de test pour le frontend) : chaque situation
du tableau ci-dessus a été vérifiée dans le navigateur, sur téléphone et sur ordinateur.

`ExpirationReservationsTest` (SCRUM-61) : réservation non honorée expirée et place libérée (disponibilité
comprise), rien avant la limite, limite exacte, réservations utilisées et annulées jamais touchées, plusieurs
réservations en un passage, relance sans effet, place qui n'est plus réservée laissée telle quelle, place libérée
payable et réservable, traitement planifié coupé pendant les tests.

`ReservationControllerTest` : réservation réussie et confirmation, place réservée retirée de la disponibilité et
refusée aux autres conducteurs, place déjà prise, créneau invalide, place inconnue, accès sans session, une seule
réservation en cours, compte agent refusé, réservations visibles par leur seul conducteur, annulation, paiement par le conducteur qui a
réservé, réservation expirée.
