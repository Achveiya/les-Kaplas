# Paiement du stationnement et de sa prolongation (US2, US4 / US17)

> **Le paiement est une simulation.** Aucun prestataire de paiement n'est appelé, aucune clé d'API
> n'est nécessaire et rien n'est débité. Le résultat dépend uniquement de la carte de test utilisée.

## Parcours

1. Le conducteur choisit une place (écran de sélection ou plan du parking) : `/paiement?placeId=…`.
2. L'écran de paiement affiche le récapitulatif, la durée et le moyen de paiement.
3. Si le paiement est accepté, le stationnement démarre et l'écran « Paiement validé » s'affiche,
   avec le reçu : `/confirmation?paiementId=…`.

**Prolongation.** Depuis le stationnement en cours, « Prolonger » mène au choix de la durée à ajouter, puis au
même écran de paiement : `/paiement?stationnementId=…&duree=30`. La fin du stationnement n'est repoussée
qu'une fois le complément payé, et la prolongation a son propre reçu.

## API

| Route | Rôle |
|---|---|
| `GET /api/places/{id}` | La place, sa zone, son parking et le tarif horaire (récapitulatif) |
| `POST /api/paiements` | Paie et démarre un stationnement, ou paie la prolongation d'un stationnement en cours |
| `GET /api/paiements/{id}` | Le reçu : type (`INITIAL` ou `PROLONGATION`), montant, référence, période payée |

Corps de `POST /api/paiements` :

```json
{ "placeId": 12, "dureeMinutes": 60, "moyen": "CB", "numeroCarte": "4242 4242 4242 4242" }
```

Pour une prolongation, `placeId` est remplacé par `stationnementId` :

```json
{ "stationnementId": 3, "dureeMinutes": 30, "moyen": "CB", "numeroCarte": "4242 4242 4242 4242" }
```

- Exactement un des deux champs `placeId` ou `stationnementId` est attendu (sinon `400`).
- `moyen` : `CB`. L'API accepte aussi `APPLE_PAY` (sans numéro de carte, toujours accepté), mais l'écran de
  paiement ne propose que la carte.
- `dureeMinutes` : de 15 minutes à 24 heures.
- **Le montant n'est pas envoyé** : le serveur le calcule (tarif horaire du parking × durée, arrondi au centime).
- **Le compte est facultatif** : avec un jeton de session valide dans `Authorization: Bearer <jeton>`, le
  paiement et le stationnement sont rattachés au conducteur connecté, et le reçu porte son nom
  (`"payeur": "Camille M."`). Sans jeton, c'est un paiement sans compte et le reçu ne change pas.
  Voir [authentification-us16.md](authentification-us16.md).

| Réponse | Cas | Effet |
|---|---|---|
| `201` | Paiement accepté | Le paiement est enregistré ; le stationnement est créé et la place passe à « occupée », ou la fin du stationnement est repoussée (prolongation) |
| `402` | Moyen de paiement refusé, avec le motif dans `message` | Rien n'est enregistré |
| `503` | Erreur technique | Rien n'est enregistré |
| `409` | La place n'est plus libre, ou le stationnement à prolonger est expiré ou terminé | Rien n'est enregistré |
| `404` / `400` | Place ou stationnement inconnu / requête invalide | Rien n'est enregistré |
| `401` | Le jeton envoyé est inconnu, expiré ou fermé | Rien n'est enregistré |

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

- **Véhicule** : les comptes n'ont pas encore leurs véhicules. Tous les stationnements sont enregistrés
  pour le véhicule de test (`AB-123-CD`), y compris ceux d'un conducteur connecté.
- **Paiement refusé** : il n'est pas enregistré, car un paiement est rattaché à un stationnement et
  aucun stationnement n'est créé dans ce cas.

## Stripe en mode test

Avec une clé Stripe **de test**, chaque paiement accepté passe aussi par Stripe (aucun débit réel) et apparaît dans
le tableau de bord Stripe ; une réservation annulée assez tôt y est **vraiment remboursée**.

1. Créer un compte Stripe (gratuit), copier la clé secrète de test (`sk_test_…`).
2. La mettre dans `backend/.env.local` (ignoré par git) : `STRIPE_SECRET_KEY=sk_test_…`
3. Lancer le backend normalement : la clé est lue au démarrage (`spring.config.import`).

- Les règles ne changent pas : 4242 acceptée, 0002 refusée, 0119 erreur technique.
- Le numéro de carte n'est jamais envoyé à Stripe : le serveur utilise le moyen de paiement de test officiel
  `pm_card_visa`. La référence du paiement devient l'identifiant Stripe (`pi_…`).
- Sans clé (tests, CI GitHub Actions), tout reste simulé : aucun test n'appelle Stripe.
- Code : `SimulateurPaiement` (`encaisserAvecStripe`, `rembourser`).
