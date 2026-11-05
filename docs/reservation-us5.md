# Réserver une place à l'avance (US5, SCRUM-25)

Le conducteur connecté réserve une place pour un créneau et **paie ce créneau en réservant** : la place lui est
tenue jusqu'à son arrivée.

> **Pourquoi payer d'avance** (retour des enseignants à la démo du sprint 2) : une réservation gratuite bloque une
> place pour un conducteur qui peut ne jamais venir, et le parking perd la recette de cette place. Avec le paiement
> d'avance et une annulation gratuite limitée dans le temps, le parking ne perd plus d'argent et le client garde une
> porte de sortie (même principe que Zenpark ou Onepark).

> **État d'avancement.** L'API (SCRUM-59), les écrans (SCRUM-60) et l'expiration automatique (SCRUM-61) sont faits.
> La confirmation par e-mail relève de SCRUM-23.

## Parcours à l'écran

1. **Choisir une place** (`/choisir-place?parkingId=1`) : le conducteur a choisi le gabarit de son véhicule (voir
   [modele-donnees-us1.md](modele-donnees-us1.md#gabarit-du-véhicule)). Sur la fiche d'une place libre, un seul
   bouton « Réserver », avec « Maintenant » (paiement et stationnement tout de suite, US2) ou « Plus tard » (cette
   réservation). Sans compte, « Plus tard » passe par la connexion puis revient ici.
2. **Réserver une place** (`/reservation?placeId=12`) : l'heure d'arrivée (maintenant, dans 30 min, 1 h, 2 h, 4 h,
   ou une heure précise) et la durée (30 min, 1 h, 2 h, 4 h, ou une autre durée) ; le prix s'affiche sur le bouton
   (« Continuer · 3,60 € »). Le récapitulatif montre le total, **« Annulation gratuite jusqu'à … »** en vert (en
   orange si l'arrivée est dans moins de 30 min : l'annulation ne sera plus remboursée), le choix du paiement, puis
   « Payer et réserver · 3,60 € ».
3. **Ma réservation** (`/reservation-detail?id=4`) : la référence `RES-…`, le statut « À venir » puis « En cours »,
   le montant payé, l'heure limite de l'annulation gratuite, « Je suis arrivé » et « Annuler ma réservation ». La
   demande de confirmation d'annulation dit si le conducteur sera remboursé.
4. **Je suis arrivé** : possible à partir de 15 min avant le début du créneau. Le stationnement démarre tout de
   suite et se termine à la **fin exacte du créneau payé** ; il n'y a rien à repayer ni de durée à choisir. Le
   conducteur arrive sur le suivi de son stationnement ; le paiement de la réservation devient son reçu.
5. **Mon compte** : un rappel « Réservation à venir » (ou « en cours ») sur l'accueil du compte, et la rubrique
   « Mes réservations » (`/mon-compte?vue=reservations`) avec l'état de chacune : à venir, en cours, utilisée,
   annulée (remboursée ou non), expirée.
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
| Carte refusée ou erreur du paiement simulé | Message du paiement ; rien n'est réservé |
| « Je suis arrivé » trop tôt | Bouton grisé « Arrivée possible dès HH:MM » |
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
- **Paiement à la réservation** : le créneau entier est payé en réservant (tarif horaire × durée, paiement simulé :
  mêmes cartes de test que [paiement-us2.md](paiement-us2.md)). Carte refusée ou erreur : rien n'est réservé.
- **Annulation** : possible tant que la réservation n'est ni utilisée ni expirée ; la place redevient libre.
  - jusqu'à **30 minutes avant l'arrivée** : remboursement intégral (`montantRembourse`, `rembourseLe`) ;
  - après : la place est libérée, mais le montant est conservé.
- **Non-présentation** : la réservation expire 15 min après le début du créneau, la place est libérée, le montant
  est conservé.
- **Se présenter** (`POST /api/reservations/{id}/arrivee`) : à partir de 15 minutes avant le début. Le
  stationnement démarre et se termine à la fin du créneau ; la réservation devient « honorée » et la place
  « occupée ». Payer la place une seconde fois par `POST /api/paiements` est refusé (409).
- **Une réservation en cours par conducteur.**

## API

En-tête `Authorization: Bearer <jeton>` sur toutes les routes (voir [authentification-us16.md](authentification-us16.md)).

| Route | Rôle | Réponses |
|---|---|---|
| `POST /api/reservations` | Réserve une place sur un créneau | 201, 400, 401, 403, 404, 409 |
| `GET /api/reservations` | Les réservations du conducteur, de la plus récente à la plus ancienne | 200, 401 |
| `GET /api/reservations/{id}` | Une réservation du conducteur | 200, 401, 404 |
| `DELETE /api/reservations/{id}` | Annule la réservation (remboursée si 30 min ou plus avant l'arrivée) | 200, 401, 404, 409 |
| `POST /api/reservations/{id}/arrivee` | Le conducteur est arrivé : démarre le stationnement jusqu'à la fin du créneau ; renvoie le reçu | 201, 401, 404, 409 |

Requête de réservation (`debut` en heure locale, à la minute) :

```json
{ "placeId": 12, "debut": "2026-10-13T18:30", "dureeMinutes": 90, "moyen": "CB", "numeroCarte": "4242 4242 4242 4242" }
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
  "stationnementId": null,
  "clotureeLe": null,
  "montantPaye": 3.60,
  "annulationGratuiteJusqua": "2026-10-13T18:00:00",
  "montantRembourse": null,
  "rembourseLe": null,
  "arriveeDes": "2026-10-13T18:15:00"
}
```

`statut` : `CONFIRMEE` (affichée « À venir » avant `debut`, « En cours » ensuite), `HONOREE` (le conducteur s'est
présenté, `stationnementId` est renseigné), `ANNULEE` ou `EXPIREE`. `montantPaye` est null pour une réservation
faite avant le paiement d'avance : elle se paie alors encore à l'arrivée par l'écran de paiement.

### Erreurs

Toutes les erreurs ont la forme `{ "code": "…", "message": "…" }`.

| Statut | Code | Cas |
|---|---|---|
| 400 | `CRENEAU_INVALIDE` | Heure d'arrivée absente, mal formée, passée ou à plus de 24 heures ; durée hors limites |
| 400 | `PLACE_REQUISE` | `placeId` absent |
| 400 | `PAIEMENT_REQUIS` | `moyen` absent |
| 402 | `PAIEMENT_REFUSE` | Carte refusée, absente ou qui n'est pas une carte de test : rien n'est réservé |
| 503 | `ERREUR_TECHNIQUE` | Erreur technique simulée du paiement : rien n'est réservé |
| 401 | `NON_AUTHENTIFIE` | Pas de session, ou session expirée |
| 403 | `RESERVE_AUX_CONDUCTEURS` | Le compte connecté est un compte agent ou gestionnaire |
| 404 | `PLACE_INCONNUE` | La place n'existe pas |
| 404 | `RESERVATION_INCONNUE` | La réservation n'existe pas, ou appartient à un autre conducteur |
| 409 | `PLACE_INDISPONIBLE` | La place est occupée, déjà réservée ou hors service |
| 409 | `RESERVATION_EN_COURS` | Le conducteur a déjà une réservation en cours |
| 409 | `RESERVATION_CLOTUREE` | Annulation ou arrivée sur une réservation déjà annulée, utilisée ou expirée |
| 409 | `ARRIVEE_TROP_TOT` | Arrivée signalée plus de 15 min avant le début du créneau |
| 409 | `RESERVATION_NON_PAYEE` | Ancienne réservation sans paiement d'avance : elle se paie par l'écran de paiement |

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
- **Remboursement simulé** : comme le paiement, il n'est que noté (montant et date) ; aucun virement réel.
- **Arrivée en avance** : jusqu'à 15 min avant le créneau, le conducteur profite de ces minutes sans les payer.
- **La place est bloquée dès la réservation**, pas seulement pendant le créneau : c'est pourquoi l'avance est
  limitée à 24 heures.
- **Véhicule** : comme pour le paiement, la réservation est enregistrée pour le véhicule de test `AB-123-CD`.
- La table `reservation` n'est pas encore dans le schéma de [modele-donnees-us1.md](modele-donnees-us1.md).

## Données de démonstration

Avec le profil `local`, la conductrice de test a deux réservations passées pour que « Mes réservations » ne soit pas
vide, et qu'on voie les deux cas de la règle : une **annulée une heure avant, remboursée**, et une **expirée sans
présentation, non remboursée**. Elle n'a aucune réservation en cours : celle de la démonstration se fait à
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
réservation en cours, compte agent refusé, réservations visibles par leur seul conducteur, annulation, réservation
expirée ; paiement d'avance (montant payé, paiement absent ou refusé : rien n'est réservé), annulation remboursée
30 min avant ou plus, annulation tardive non remboursée, arrivée qui démarre le stationnement jusqu'à la fin du
créneau sans repayer (et double paiement refusé), arrivée trop tôt ou sur la réservation d'un autre refusée.
