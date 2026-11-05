# Compte et connexion (US16, SCRUM-32)

Le conducteur crée un compte, se connecte, modifie son profil et son mot de passe, et se déconnecte.

> **Le compte est facultatif.** Tout le parcours (carte, choix de la place, paiement, prolongation)
> fonctionne sans compte, par le lien « Continuer sans compte » de l'écran de connexion. Quand le
> conducteur est connecté, ses paiements et ses stationnements sont rattachés à son compte.

## Parcours

1. Au lancement, l'application affiche l'écran de connexion : `/connexion`.
2. Le conducteur se connecte, crée un compte (`/inscription`) ou choisit « Continuer sans compte ».
3. Il arrive sur la carte. Connecté, il y voit une pastille à ses initiales qui ouvre
   « Mon compte » (`/mon-compte`) : ses paiements, son profil, son mot de passe, la déconnexion.
4. Sur l'écran de paiement, l'étape « Compte » affiche « Connecté en tant que … » ou « Paiement sans
   compte ». Depuis cette étape, il peut se connecter ou créer un compte, puis revient à son paiement.

La session est conservée après un rechargement de la page. Le choix « Continuer sans compte » vaut
pour l'onglet en cours.

## Compte de démonstration

Avec le profil `local` (données de test) :

| E-mail | Mot de passe |
|---|---|
| `camille.martin@example.com` | `demo-kaplas` |

Ce compte et son mot de passe ne sont définis que dans le jeu de données de test
(`DonneesDeTest.java`, profil `seed`) : ils n'existent pas en production. En développement
(`npm run dev`), l'écran de connexion rappelle l'e-mail dans « Mode démonstration » et le préremplit ;
ce bloc est absent de l'application compilée pour la production. Le mot de passe n'est pas dans le
code de l'application et se saisit à la main.

## API

| Route | Rôle | Réponses |
|---|---|---|
| `POST /api/auth/inscription` | Crée le compte et ouvre une session | 201, 400, 409 |
| `POST /api/auth/connexion` | Ouvre une session | 200, 401 |
| `POST /api/auth/deconnexion` | Ferme la session | 204, 401 |
| `GET /api/auth/moi` | Le profil du compte connecté | 200, 401 |
| `PATCH /api/auth/moi` | Modifie le prénom, le nom et l'e-mail | 200, 400, 401, 409 |
| `PATCH /api/auth/moi/mot-de-passe` | Change le mot de passe (l'ancien est exigé, sauf pour le mot de passe de secours d'un compte créé par SSO : voir [sso-us15.md](sso-us15.md)) | 204, 400, 401 |
| `GET /api/auth/moi/paiements` | Les paiements du compte, du plus récent au plus ancien | 200, 401 |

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

## Compte et paiement

`POST /api/paiements` lit le jeton s'il est présent (voir [paiement-us2.md](paiement-us2.md)) :

| Requête | Résultat |
|---|---|
| Sans en-tête `Authorization` | Paiement sans compte, comme avant : ni le paiement ni le stationnement n'ont de compte |
| Jeton valide | Le paiement et le stationnement créé sont rattachés au compte ; le reçu porte `"payeur": "Camille M."` |
| Jeton inconnu, expiré ou fermé | 401 `NON_AUTHENTIFIE`, rien n'est payé ni enregistré |

- Le reçu d'un paiement sans compte ne change pas : il n'a pas de champ `payeur`.
- Une prolongation payée en étant connecté est rattachée au compte de celui qui paie ; le
  stationnement reste celui du conducteur qui l'a démarré.
- Si la session a expiré au moment de payer, l'écran le dit, ferme la session et laisse le choix :
  se reconnecter, ou confirmer à nouveau pour payer sans compte.
- Le reçu se consulte par son adresse, sans connexion : il n'affiche que le prénom et l'initiale du
  nom, jamais l'e-mail.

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

- Pas de « Mot de passe oublié » ni de vérification de l'e-mail. La connexion par le compte professionnel de
  l'organisation (SSO OpenID Connect) est décrite dans [sso-us15.md](sso-us15.md) (US15).
- Pas de limite au nombre de tentatives de connexion.
- Les comptes n'ont pas encore leurs véhicules : tous les stationnements sont enregistrés pour le
  véhicule de test `AB-123-CD`, y compris ceux d'un conducteur connecté.
- Les paiements faits sans compte ne sont pas rattachés après coup à un compte créé ensuite.
- Le reçu et le suivi d'un stationnement restent accessibles par leur adresse, sans connexion.

## Tests

`AuthControllerTest` : inscription valide, e-mail déjà pris, e-mail ou mot de passe invalide,
connexion valide, mauvais mot de passe, mot de passe jamais en clair en base, `/api/auth/moi` refusé
sans jeton, déconnexion qui invalide le jeton, modification du profil, changement de mot de passe,
absence du mot de passe dans les réponses et les journaux.

`PaiementControllerTest` : paiement avec un jeton valide (rattaché au compte), sans jeton (paiement
sans compte, reçu inchangé), jeton invalide ou fermé (401, rien d'enregistré), prolongation avec
jeton, liste des paiements du compte.
