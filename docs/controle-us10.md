# Contrôle d'un véhicule par sa plaque (US10, SCRUM-14)

L'agent de contrôle saisit une plaque d'immatriculation et voit si le véhicule est en règle ou en
infraction.

> **Le contrôle ne fait que lire.** Il ne crée aucune verbalisation et ne modifie aucun stationnement. « Verbaliser »
> ouvre l'écran de verbalisation (US13, voir [verbalisation-us13.md](verbalisation-us13.md)).

## Parcours

1. L'agent se connecte : il arrive sur son tableau de bord (`/agent`, voir [accueil-agent-us11.md](accueil-agent-us11.md)).
   Il saisit la plaque dans « Contrôler ou verbaliser » et appuie sur « Vérifier » ; l'écran `/controle-verification`
   reste accessible par son adresse.
2. Il saisit la plaque et appuie sur « Vérifier ».
3. Le résultat s'affiche : `/controle-resultat?plaque=AB-123-CD`.
4. « Nouveau contrôle » revient à la saisie.

| Cas | Ce que voit l'agent |
|---|---|
| Stationnement payé, fin non dépassée | Bandeau vert « En règle », valide jusqu'à l'heure de fin. Aucune action de verbalisation |
| Stationnement expiré | Bandeau rouge « En infraction », motif « Stationnement expiré depuis … », action « Verbaliser » |
| Aucun stationnement en cours | Bandeau rouge « En infraction », motif « Aucun stationnement payé en cours », action « Verbaliser » |
| Plaque inconnue | « Aucun véhicule trouvé ». Aucune verbalisation n'est créée |
| Plaque mal saisie | Message d'erreur sur l'écran de saisie, qui invite à la corriger. Le serveur n'est pas appelé |

Sous le résultat : le type de véhicule, le parking, la place, la période payée et l'heure du contrôle.

## Comptes de démonstration

Avec le profil `local` (données de test, voir [authentification-us16.md](authentification-us16.md)
pour le mot de passe) :

| Compte | Rôle |
|---|---|
| `sami.durand@example.com` | Agent de contrôle |
| `camille.martin@example.com` | Conductrice : l'écran de contrôle lui est refusé |

Plaques à essayer :

| Plaque | Résultat |
|---|---|
| `GH-789-JK` | En règle (stationnement payé pour 4 heures à partir du démarrage du serveur) |
| `EF-456-GH` | En infraction : stationnement expiré |
| `JK-012-LM` | En infraction : aucun stationnement |
| `ZZ-999-ZZ` | Aucun véhicule trouvé |
| `AB-12` | Plaque mal saisie |

## API

`GET /api/controle/verifier?plaque=AB-123-CD`, avec l'en-tête `Authorization: Bearer <jeton>` de la
session d'un agent.

```json
{
  "immatriculation": "EF-456-GH",
  "typeVehicule": "UTILITAIRE",
  "statut": "EN_INFRACTION",
  "motif": "STATIONNEMENT_EXPIRE",
  "messageMotif": "Stationnement expiré depuis 20:46.",
  "verbalisationPossible": true,
  "parking": "Parking Cité Descartes",
  "zone": "A",
  "niveau": 0,
  "place": "A15",
  "debut": "2026-10-08T19:46:00",
  "finPrevue": "2026-10-08T20:46:00",
  "controleLe": "2026-10-08T21:11:00"
}
```

- `statut` : `EN_REGLE` ou `EN_INFRACTION`.
- `motif` : `STATIONNEMENT_EXPIRE` ou `AUCUN_STATIONNEMENT` ; absent pour un véhicule en règle.
- Les champs du stationnement sont vides si le véhicule n'en a aucun.

| Statut | Code | Cas |
|---|---|---|
| 400 | `PLAQUE_INVALIDE` | La plaque n'a pas le format `AA-123-AA` |
| 404 | `VEHICULE_INCONNU` | Aucun véhicule ne porte cette plaque |
| 401 | `NON_AUTHENTIFIE` | Pas de session, ou session expirée |
| 403 | `ACCES_REFUSE` | Le compte connecté n'est ni agent ni gestionnaire |

## Règles

- **Format de la plaque** : celui des plaques actuelles, `AA-123-AA`. Les minuscules, les espaces et
  l'absence de tirets sont acceptés (`ab123cd` est lu `AB-123-CD`). L'ancien format (`1234 AB 75`)
  n'est pas reconnu.
- **En règle** : le véhicule a un stationnement payé dont la fin n'est pas dépassée. S'il en a
  plusieurs, c'est celui qui se termine le plus tard qui est affiché.
- **En infraction** : sinon. Un stationnement terminé (le conducteur est reparti) ne compte pas.
- **Accès** : l'écran et la route sont réservés aux rôles agent et gestionnaire.

## Limites connues

- Seule la vérification par plaque est faite ; la vérification par badge ne l'est pas.
- « Verbaliser » ouvre l'écran de verbalisation (US13) avec la plaque et le motif du contrôle.
- Tous les stationnements payés depuis l'application sont au nom du véhicule de test `AB-123-CD`
  (les comptes n'ont pas encore leurs véhicules) : c'est donc lui qui apparaît en règle après un paiement.
- Un compte agent ne se crée pas depuis l'application : l'inscription crée un compte conducteur.

## Tests

`ControleControllerTest` : véhicule et statut affichés, véhicule en règle sans verbalisation,
stationnement expiré avec son motif, véhicule sans stationnement, stationnement valide qui l'emporte
sur un ancien, plaque inconnue sans rien enregistrer, plaque mal saisie, saisie en minuscules ou sans
tirets, accès refusé sans session ou à un conducteur.
