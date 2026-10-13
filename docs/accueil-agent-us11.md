# Tableau de bord de l'agent (US11)

Premier écran de l'agent de contrôle après sa connexion (`/agent`, onglet « Accueil »). La barre de navigation de
l'agent n'a que deux onglets, « Accueil » et « Historique » : le contrôle et la verbalisation se lancent depuis
l'accueil, et leurs écrans restent rattachés à l'onglet « Accueil ». Il réunit ce dont l'agent a
besoin en arrivant sur le terrain, et se met à jour tout seul.

## Contenu

| Bloc | Ce qu'il montre | Actions |
|---|---|---|
| Contrôler ou verbaliser | Le champ plaque | « Vérifier » ouvre le résultat du contrôle (US10) ; « Verbaliser » ouvre la verbalisation (US13) avec la plaque, ou sans plaque si le champ est vide |
| Ma journée | Infractions relevées par l'agent depuis minuit et leur montant (hors annulées), infractions de toute l'équipe, envois au service de verbalisation à distance à reprendre (en attente, en échec ou refusés, quelle que soit leur date) | Chaque envoi à reprendre ouvre son résultat, avec « Réessayer maintenant » (US13) |
| À contrôler | Les véhicules dont le stationnement a expiré et qui ne sont pas encore verbalisés, du plus ancien dépassement au plus récent (20 au plus, avec le total) | « Contrôler » (US10) et « Verbaliser » pour dépassement de temps (US13) |
| Occupation en temps réel | Pour chaque parking puis chaque zone : taux d'occupation, places libres, réservées, hors service, véhicules à contrôler | — |

Un véhicule n'est plus « à contrôler » quand il a été verbalisé pour ce dépassement (une infraction annulée ne compte
pas), quand son stationnement est terminé, ou quand il a payé un nouveau stationnement encore valide.

Le taux d'occupation est la part des places en service (hors places hors service) occupées ou réservées.

## Mise à jour

L'écran interroge le serveur toutes les 30 secondes tant que l'onglet est affiché, tout de suite quand l'agent y
revient, et à la demande (« Actualiser »). L'heure de la dernière mise à jour est affichée. Si le serveur ne répond
pas, les derniers chiffres restent affichés avec un message.

## API

`GET /api/agent/tableau-de-bord`, avec l'en-tête `Authorization: Bearer <jeton>` d'un agent ou d'un gestionnaire
(401 sans session, 403 pour un conducteur).

```json
{
  "genereLe": "2026-10-12T14:39:07",
  "journee": {
    "infractionsRelevees": 3,
    "montantTotal": 105.00,
    "infractionsEquipe": 3,
    "aReprendre": 1,
    "infractionsAReprendre": [
      { "id": 12, "immatriculation": "ER-500-ER", "motif": "STATIONNEMENT_GENANT",
        "statutTransmission": "EN_ATTENTE", "dateInfraction": "2026-10-12T14:39:07" }
    ]
  },
  "totalAControler": 1,
  "aControler": [
    { "stationnementId": 3, "immatriculation": "EF-456-GH", "typeVehicule": "UTILITAIRE",
      "parkingId": 3, "parking": "Parking Cité Descartes", "zoneId": 4, "zone": "A", "niveau": 0, "place": "A15",
      "finPrevue": "2026-10-12T14:13:53", "minutesDepassement": 25 }
  ],
  "occupation": [
    { "parkingId": 3, "parking": "Parking Cité Descartes", "places": 25, "libres": 17, "occupees": 8,
      "reservees": 0, "horsService": 0, "aControler": 1,
      "zones": [
        { "zoneId": 5, "zone": "B", "zoneNom": "Niveau -1 - Zone B", "niveau": -1, "places": 10, "libres": 7,
          "occupees": 3, "reservees": 0, "horsService": 0, "aControler": 0 }
      ] }
  ]
}
```

Tout se calcule en quelques requêtes groupées (places par zone et par statut, stationnements expirés avec leur
véhicule et leur lieu, résumé des infractions), quel que soit le nombre de parkings : l'appel reste léger même
rafraîchi toutes les 30 secondes. Les stationnements expirés s'appuient sur l'index `(statut, fin_prevue)` de la
table `stationnement`.

## Limites connues

- L'occupation vient du statut des places (`place.statut`), mis à jour par le paiement ; il n'y a pas encore de
  capteurs, ni de libération automatique d'une place à la fin d'un stationnement.
- Pas d'affectation d'un agent à certains parkings : chaque agent voit tous les parkings.
- Les mises à jour se font par interrogation régulière (toutes les 30 s), pas en temps réel par WebSocket.

## Tests

`AgentControllerTest` (6 tests) : places comptées par statut pour chaque zone et chaque parking, zones triées par
niveau ; véhicules à contrôler triés par dépassement, avec leur lieu, et comptés par zone et par parking ; véhicule
déjà verbalisé, reparti ou qui a payé de nouveau exclu, infraction annulée non prise en compte ; journée de l'agent
(montant hors annulées, équipe, envois à reprendre y compris d'un autre jour) ; journée vide ; accès réservé aux agents.
