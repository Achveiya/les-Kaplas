# Paiement du stationnement (US2)

> **Le paiement est une simulation.** Aucun prestataire de paiement n'est appelé, aucune clé d'API
> n'est nécessaire et rien n'est débité. Le résultat dépend uniquement de la carte de test utilisée.

## Parcours

1. Le conducteur choisit une place (écran de sélection ou plan du parking) : `/paiement?placeId=…`.
2. L'écran de paiement affiche le récapitulatif, la durée et le moyen de paiement.
3. Si le paiement est accepté, le stationnement démarre et l'écran « Paiement validé » s'affiche,
   avec le reçu : `/confirmation?paiementId=…`.

## API

| Route | Rôle |
|---|---|
| `GET /api/places/{id}` | La place, sa zone, son parking et le tarif horaire (récapitulatif) |
| `POST /api/paiements` | Paie et démarre le stationnement |
| `GET /api/paiements/{id}` | Le reçu : montant, référence, stationnement payé |

Corps de `POST /api/paiements` :

```json
{ "placeId": 12, "dureeMinutes": 60, "moyen": "CB", "numeroCarte": "4242 4242 4242 4242" }
```

- `moyen` : `CB`. L'API accepte aussi `APPLE_PAY` (sans numéro de carte, toujours accepté), mais l'écran de
  paiement ne propose que la carte.
- `dureeMinutes` : de 15 minutes à 24 heures.
- **Le montant n'est pas envoyé** : le serveur le calcule (tarif horaire du parking × durée, arrondi au centime).

| Réponse | Cas | Effet |
|---|---|---|
| `201` | Paiement accepté | Le paiement est enregistré, le stationnement est créé, la place passe à « occupée » |
| `402` | Moyen de paiement refusé, avec le motif dans `message` | Rien n'est enregistré |
| `503` | Erreur technique | Rien n'est enregistré |
| `409` | La place n'est plus libre | Rien n'est enregistré |
| `404` / `400` | Place inconnue / requête invalide | Rien n'est enregistré |

## Cartes de test

| Numéro | Résultat |
|---|---|
| `4242 4242 4242 4242` | Paiement accepté |
| `4000 0000 0000 0002` | Carte refusée par la banque (`402`) |
| `4000 0000 0000 0119` | Erreur technique (`503`) |
| Tout autre numéro | Refusé : seul un moyen de paiement de test est accepté (`402`) |

## Données personnelles

Le numéro de carte n'est ni conservé en base, ni écrit dans les logs, ni renvoyé dans une réponse
ou un message d'erreur. Seule une référence de transaction simulée (`SIMU-…`) est enregistrée.

## Limites actuelles

- **Véhicule** : tant que la connexion (US16) n'existe pas, le stationnement est enregistré pour le
  véhicule du conducteur de test (`AB-123-CD`). Il sera remplacé par celui du conducteur connecté.
- **Paiement refusé** : il n'est pas enregistré, car un paiement est rattaché à un stationnement et
  aucun stationnement n'est créé dans ce cas.
- **Prolongation** : prolonger un stationnement n'enregistre pas encore de paiement.
