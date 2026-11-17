# Payer une amende (conducteur)

> En tant que conducteur, je souhaite être prévenu de mon infraction et la payer dans l'application, afin de régler
> mon amende sans me déplacer.

- **Prévenu** : à la verbalisation, le conducteur (propriétaire du véhicule, sinon payeur du stationnement) reçoit un
  avis d'amende par e-mail (`NotificationService.envoyerAvisAmende` ; écrit dans les logs sans serveur de mail) et
  voit « 1 amende à payer · 35,00 € » sur l'accueil de « Mon compte ».
- **Payer** : « Mon compte » → « Mes amendes » → « Payer ». Même paiement que le stationnement : Stripe en mode test
  si la clé est fournie (voir [paiement-us2.md](paiement-us2.md#stripe-en-mode-test)), simulé sinon.
- **Règles** : une amende payée passe à `PAYEE` (date et référence du paiement) et ne se paie pas deux fois ; une
  amende contestée ou annulée ne se paie pas en ligne ; un conducteur ne voit que ses amendes.

| Route | Rôle | Réponses |
|---|---|---|
| `GET /api/amendes` | Les amendes du conducteur connecté | 200, 401 |
| `POST /api/amendes/{id}/paiement` `{ moyen, numeroCarte }` | Paie l'amende | 200, 401, 402 carte refusée, 404, 409 `AMENDE_DEJA_PAYEE` / `AMENDE_NON_PAYABLE` |

Démo : Camille (`camille.martin@example.com`) a une amende de 35 € à payer sur AB-123-CD.

Tests : `AmendeControllerTest` (liste et paiement, double paiement refusé, carte refusée sans effet, autre conducteur
et sans session refusés, amende annulée non payable).

## Voir les vrais e-mails (Mailpit)

```bash
./scripts/mailpit.sh          # boîte mail locale (podman ou docker) : http://localhost:8025
```
Puis ajouter dans `backend/.env.local` : `spring.mail.host=localhost` et `spring.mail.port=1025`, et relancer le
backend. La confirmation de réservation et l'avis d'amende arrivent alors dans la boîte, adressés au conducteur.
Sans ces lignes, les e-mails sont seulement écrits dans les logs (tests et CI inchangés).
