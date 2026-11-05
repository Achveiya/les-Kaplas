# Tableau de bord de l'agent (US11)

Premier écran de l'agent de contrôle après sa connexion (`/agent`, onglet « Contrôle »). Onglets de l'agent :
« Contrôle » et « Historique ». Le gestionnaire arrive, lui, sur « Occupation » (US12), puis a « Allocations »,
« Contrôle » et « Historique ». Le contrôle et la verbalisation restent rattachés à l'onglet « Contrôle ».

L'écran a été simplifié avant la démo du sprint 3 (maquette validée en équipe) : fond blanc, listes à filets plutôt
que des cartes, une seule couleur d'accent, du rouge seulement pour les infractions, et aucune information répétée.

## Contenu

| Bloc | Ce qu'il montre | Actions |
|---|---|---|
| Contrôler une plaque | Un champ plaque et un bouton | « Contrôler » ouvre le résultat (US10) ; c'est là que « Verbaliser » apparaît, déjà rempli, si le véhicule est en infraction. « Verbaliser sans contrôle » (lien discret) pour un stationnement gênant |
| Aujourd'hui | Une ligne : « 2 infractions · 70,00 € » (infractions de l'agent depuis minuit, hors annulées), et un rappel s'il reste des envois au service de verbalisation à reprendre | Lien vers l'historique |
| À contrôler | Les véhicules dont le stationnement a expiré et qui ne sont pas encore verbalisés, du plus ancien dépassement au plus récent (20 au plus) : plaque, lieu, retard (« +38 min »). Le seul badge rouge de l'écran donne le total | « Contrôler » |
| Occupation | Une ligne par parking : places libres / total, taux et une barre fine | Un clic sur la ligne ouvre le détail par zone |

Un véhicule n'est plus « à contrôler » quand il a été verbalisé pour ce dépassement (une infraction annulée ne compte
pas), quand son stationnement est terminé, ou quand il a payé un nouveau stationnement encore valide.

Le taux d'occupation est la part des places en service (hors places hors service) occupées ou réservées.

## Mise à jour

L'écran interroge le serveur toutes les 30 secondes tant que l'onglet est affiché, et tout de suite quand l'agent y
revient. Si le serveur ne répond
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
