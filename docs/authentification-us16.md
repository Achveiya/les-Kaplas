# Compte et connexion (US16, SCRUM-32)

Le conducteur crée un compte, se connecte, modifie son profil et son mot de passe, et se déconnecte.

> **Les comptes ne sont pas encore reliés aux stationnements ni aux paiements.** Le parcours de
> démonstration (carte, plan, paiement, prolongation) fonctionne sans compte, par le lien
> « Continuer sans compte » de l'écran de connexion.

## Parcours

1. Au lancement, l'application affiche l'écran de connexion : `/connexion`.
2. Le conducteur se connecte, crée un compte (`/inscription`) ou choisit « Continuer sans compte ».
3. Il arrive sur la carte. Connecté, il y voit une pastille à ses initiales qui ouvre
   « Mon compte » (`/mon-compte`) : profil, mot de passe, déconnexion.

La session est conservée après un rechargement de la page. Le choix « Continuer sans compte » vaut
pour l'onglet en cours.

## Compte de démonstration

Avec le profil `local` (données de test) :

| E-mail | Mot de passe |
|---|---|
| `camille.martin@example.com` | `demo-kaplas` |

Ce compte et son mot de passe ne sont définis que dans le jeu de données de test
(`DonneesDeTest.java`, profil `seed`) : ils n'existent pas en production. L'écran de connexion
rappelle l'e-mail dans « Mode démonstration » et le préremplit ; le mot de passe, lui, n'est pas
dans le code de l'application et se saisit à la main.

## API

| Route | Rôle | Réponses |
|---|---|---|
| `POST /api/auth/inscription` | Crée le compte et ouvre une session | 201, 400, 409 |
| `POST /api/auth/connexion` | Ouvre une session | 200, 401 |
| `POST /api/auth/deconnexion` | Ferme la session | 204, 401 |
| `GET /api/auth/moi` | Le profil du compte connecté | 200, 401 |
| `PATCH /api/auth/moi` | Modifie le prénom, le nom et l'e-mail | 200, 400, 401, 409 |
| `PATCH /api/auth/moi/mot-de-passe` | Change le mot de passe (l'ancien est exigé) | 204, 400, 401 |

Inscription :

```json
{ "prenom": "Camille", "nom": "Martin", "email": "camille@exemple.fr", "motDePasse": "…" }
```

Réponse de l'inscription et de la connexion :

```json
{
  "jeton": "…",
  "expireLe": "2026-10-13T10:00:00Z",
  "utilisateur": { "id": 1, "prenom": "Camille", "nom": "Martin", "email": "camille@exemple.fr", "role": "CONDUCTEUR" }
}
```

Les routes protégées attendent l'en-tête `Authorization: Bearer <jeton>`.

### Erreurs

Toutes les erreurs ont la forme `{ "code": "…", "message": "…" }`.

| Statut | Code | Cas |
|---|---|---|
| 400 | `CHAMP_INVALIDE` | Prénom ou nom vide ou trop long |
| 400 | `EMAIL_INVALIDE` | E-mail mal formé |
| 400 | `MOT_DE_PASSE_INVALIDE` | Mot de passe de moins de 8 caractères ou de plus de 72 octets |
| 400 | `ANCIEN_MOT_DE_PASSE_INCORRECT` | Changement de mot de passe avec un mauvais mot de passe actuel |
| 401 | `IDENTIFIANTS_INCORRECTS` | E-mail inconnu **ou** mauvais mot de passe : même réponse dans les deux cas |
| 401 | `NON_AUTHENTIFIE` | Jeton absent, inconnu, expiré ou fermé par une déconnexion |
| 409 | `EMAIL_DEJA_UTILISE` | Un compte existe déjà avec cet e-mail |

## Sécurité

- Le mot de passe est haché avec **BCrypt**. Il n'est jamais enregistré en clair, jamais renvoyé par
  l'API et jamais écrit dans les journaux ; un test le vérifie.
- La connexion répond de la même façon, avec le même message, pour un e-mail inconnu et pour un
  mauvais mot de passe : l'API ne révèle pas si un e-mail a un compte.
- Le jeton de session est tiré au hasard (256 bits). Seule son empreinte SHA-256 est enregistrée en
  base : une lecture de la base ne permet pas de reprendre une session.
- Une session dure 7 jours. La déconnexion la ferme tout de suite ; un changement de mot de passe
  ferme les autres sessions du compte.
- Le navigateur garde le jeton dans `localStorage` pour retrouver la session après un rechargement.
  Le mot de passe, lui, n'y est jamais conservé.

## Limites connues

- Pas de « Mot de passe oublié », de connexion par un service tiers ni de vérification de l'e-mail.
- Pas de limite au nombre de tentatives de connexion.
- Les stationnements et les paiements ne sont pas rattachés au compte.

## Tests

`AuthControllerTest` : inscription valide, e-mail déjà pris, e-mail ou mot de passe invalide,
connexion valide, mauvais mot de passe, mot de passe jamais en clair en base, `/api/auth/moi` refusé
sans jeton, déconnexion qui invalide le jeton, modification du profil, changement de mot de passe,
absence du mot de passe dans les réponses et les journaux.
