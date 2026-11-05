# Connexion par le compte professionnel – SSO (US15, Jira SCRUM-30)

> En tant que gestionnaire, je souhaite connecter l'app aux outils professionnels existants (SSO, calendrier…) afin
> de faciliter l'accès immédiat.

Règles métier :

- L'authentification SSO respecte le protocole de l'organisation : **OpenID Connect** (au-dessus d'OAuth 2.0), flux
  « authorization code » avec PKCE, configuré par variables d'environnement.
- En cas d'échec SSO, un mode de connexion classique reste disponible.

Critère d'acceptation : étant donné qu'un utilisateur possède un compte professionnel SSO, quand il se connecte via ce
compte, alors il accède directement à l'application sans créer de nouveau compte.

Le calendrier, cité dans l'US, n'a pas de sous-tâche : il n'est pas traité ici.

## Parcours

1. L'écran de connexion affiche « Se connecter avec *Compte professionnel* » (le nom vient de `SSO_LIBELLE`) quand le
   SSO est configuré. Sinon, le bouton n'apparaît pas.
2. Le navigateur part chez le fournisseur d'identité de l'organisation (Keycloak, Microsoft Entra ID, Google
   Workspace, Okta…), où l'utilisateur se connecte avec son compte professionnel.
3. Le fournisseur renvoie au serveur (`/api/auth/sso/retour`), qui reconnaît le compte puis renvoie à l'application
   web (`/connexion/sso`). L'utilisateur arrive sur son écran d'accueil : la carte pour un conducteur, le tableau de
   bord pour un agent ou un gestionnaire.

**Aucun compte à créer** : à la première connexion, le compte Park & See est trouvé ou créé à partir de l'ID token.

| Situation | Compte utilisé |
|---|---|
| Ce compte professionnel s'est déjà connecté (même `sub`) | Le même compte, même si l'e-mail a changé dans l'annuaire |
| Un compte existe avec le même e-mail (vérifié par le fournisseur) | Ce compte, qui est relié au compte professionnel. Il garde son rôle et son mot de passe |
| Aucun compte | Un nouveau compte : prénom, nom et e-mail de l'ID token, rôle selon `SSO_CLAIM_ROLES` (conducteur par défaut), sans mot de passe |

Le rôle et l'e-mail d'un compte existant ne sont pas modifiés par le SSO : un rôle ne peut pas être retiré par
erreur, et un nouvel e-mail ne peut pas entrer en conflit avec celui d'un autre compte.

## Mode de connexion classique de secours

La connexion par e-mail et mot de passe (US16) reste **toujours proposée** sur l'écran de connexion, SSO configuré ou
non. Le SSO n'en dépend pas, et elle ne dépend pas du fournisseur d'identité.

- **Fournisseur en panne ou trop lent** : chaque appel au fournisseur est limité à `SSO_DELAI_RESEAU` (5 s par
  défaut). Le serveur ne reste pas bloqué : il renvoie le navigateur à `/connexion?sso=echec&raison=…`. L'écran
  explique l'échec selon la raison (« Le service de connexion de votre organisation ne répond pas pour le moment.
  Connectez-vous avec votre e-mail et votre mot de passe. ») au-dessus du formulaire classique.
- **Démarrage sans fournisseur** : sa configuration n'est pas lue au démarrage. Le serveur démarre et la connexion
  classique fonctionne même si le fournisseur est injoignable.
- **Panne après des connexions réussies** : la configuration du fournisseur est relue à chaque clic sur « Se connecter
  avec … », ce qui vérifie qu'il répond avant d'y envoyer l'utilisateur. Sinon l'utilisateur reste dans l'application,
  avec le message et le formulaire classique, au lieu d'arriver sur une page d'erreur du navigateur. Les clés
  publiques restent gardées. Quand le fournisseur revient, le SSO refonctionne sans redémarrer le serveur.
- **SSO non configuré, ou `/api/auth/sso/config` sans réponse** : le bouton du compte professionnel n'est pas affiché.
- **Mot de passe de secours** : un compte créé par SSO n'a pas de mot de passe, la connexion classique ne lui servirait
  donc à rien. Dans « Mon compte », la rubrique « Mot de passe de secours » lui permet d'en définir un **sans ancien
  mot de passe** : sa session prouve déjà qui il est. Ensuite, il change de mot de passe comme les autres comptes,
  ancien mot de passe exigé. `GET /api/auth/moi` renvoie `motDePasseDefini` (faux tant qu'il n'en a pas). Un compte
  existant relié au SSO garde son mot de passe.

## Configuration

Le SSO est **coupé par défaut**. Variables d'environnement du backend (`application.properties`) :

| Variable | Rôle | Défaut |
|---|---|---|
| `SSO_ACTIVE` | Active le SSO | `false` |
| `SSO_LIBELLE` | Nom affiché sur le bouton | `Compte professionnel` |
| `SSO_ISSUER_URI` | Émetteur OpenID Connect ; sa configuration est lue à `<issuer>/.well-known/openid-configuration` | — |
| `SSO_CLIENT_ID` | Identifiant de l'application chez le fournisseur | — |
| `SSO_CLIENT_SECRET` | Secret de l'application (jamais renvoyé au navigateur ni journalisé) | — |
| `SSO_REDIRECT_URI` | Adresse de retour, à déclarer chez le fournisseur | `http://localhost:3000/api/auth/sso/retour` |
| `SSO_URL_FRONTEND` | Adresse de l'application web | `http://localhost:3000` |
| `SSO_SCOPES` | Scopes demandés (`openid` est toujours ajouté) | `openid profile email` |
| `SSO_CLAIM_ROLES` | Claim des rôles ou groupes, chemin pointé accepté (`roles`, `groups`, `realm_access.roles`) | — |
| `SSO_VALEUR_GESTIONNAIRE` | Valeur de ce claim qui donne le rôle gestionnaire | — |
| `SSO_VALEUR_AGENT` | Valeur de ce claim qui donne le rôle agent | — |
| `SSO_EMAIL_VERIFIE_REQUIS` | N'accepte que les e-mails vérifiés (claim `email_verified`) | `true` |
| `SSO_DELAI_RESEAU` | Délai maximal d'un appel au fournisseur | `5s` |

Le bouton n'est proposé que si `SSO_ACTIVE=true` et que l'émetteur, l'identifiant et l'adresse de retour sont
renseignés. Exemple avec Keycloak (realm `capgemini`) :

```bash
SSO_ACTIVE=true
SSO_LIBELLE="Compte Capgemini"
SSO_ISSUER_URI=https://sso.exemple.fr/realms/capgemini
SSO_CLIENT_ID=park-and-see
SSO_CLIENT_SECRET=…
SSO_CLAIM_ROLES=realm_access.roles
SSO_VALEUR_GESTIONNAIRE=parking-gestionnaire
SSO_VALEUR_AGENT=parking-agent
```

Chez le fournisseur : client confidentiel, flux « authorization code », adresse de retour `SSO_REDIRECT_URI`,
authentification du client par `client_secret_post`. Microsoft Entra ID n'envoie pas `email_verified` : y mettre
`SSO_EMAIL_VERIFIE_REQUIS=false` seulement si l'annuaire garantit les e-mails.

En développement, Vite relaie `/api` vers le backend : l'adresse de retour passe par `http://localhost:3000`, comme
l'application.

## Sécurité

- **PKCE (S256)**, **`state`** et **`nonce`** à chaque connexion. Le `state` est aussi posé dans un cookie `HttpOnly`,
  `SameSite=Lax`, limité à `/api/auth/sso` : un retour qui ne vient pas du navigateur qui a lancé la demande est
  refusé. La demande vaut 10 minutes et une seule fois.
- **ID token validé** par le serveur : signature avec les clés publiées par le fournisseur (`jwks_uri`, RS256),
  émetteur, audience (`SSO_CLIENT_ID`), expiration et nonce. La bibliothèque est Nimbus, par
  `spring-security-oauth2-jose`. Sans `spring-security-web`, aucune chaîne de filtres Spring Security n'est activée :
  les autres routes ne changent pas.
- Le navigateur ne reçoit jamais de jeton du fournisseur. Au retour, l'adresse ne contient qu'un **code d'échange à
  usage unique valable 1 minute**, que l'application échange contre une session ordinaire (jeton Bearer de US16).
- Un compte créé par SSO n'a pas de mot de passe : la connexion par mot de passe lui est fermée.
- Les demandes en cours et les codes d'échange sont gardés en mémoire du serveur : ils ne valent que pour un serveur
  unique (plusieurs instances demanderaient de les ranger en base).

## API

| Route | Rôle | Réponses |
|---|---|---|
| `GET /api/auth/sso/config` | `{ actif, libelle }` : le SSO est-il proposé ? | 200 |
| `GET /api/auth/sso/autorisation` | Redirection vers le fournisseur d'identité (et cookie de la demande) | 302 |
| `GET /api/auth/sso/retour` | Adresse de retour du fournisseur ; redirige vers l'application | 302 |
| `POST /api/auth/sso/echange` | `{ code }` → la session, comme `POST /api/auth/connexion` | 200, 401 |

`/api/auth/sso/retour` redirige vers `/connexion/sso?code=…` en cas de succès, sinon vers
`/connexion?sso=echec&raison=<CODE>` :

| Raison | Cause |
|---|---|
| `SSO_INACTIF` | SSO non configuré |
| `FOURNISSEUR_INJOIGNABLE` | Fournisseur en panne ou trop lent |
| `CONFIGURATION_SSO_INVALIDE` | Configuration publiée par le fournisseur incomplète ou émetteur différent |
| `REFUS_FOURNISSEUR` | Connexion refusée ou annulée chez le fournisseur |
| `DEMANDE_INVALIDE`, `DEMANDE_EXPIREE` | Retour sans demande de ce navigateur, déjà utilisé, ou après 10 minutes |
| `ECHANGE_REFUSE` | Le fournisseur a refusé l'échange du code |
| `JETON_INVALIDE` | ID token mal signé, expiré, pour une autre application ou un autre nonce |
| `EMAIL_ABSENT`, `EMAIL_NON_VERIFIE` | L'ID token ne permet pas de reconnaître le compte |
| `COMPTE_DEJA_LIE` | Le compte de cet e-mail est déjà relié à un autre compte professionnel |

## Vérification avec un vrai fournisseur

Le parcours a été vérifié dans Chromium contre Keycloak 26 (realm de test importé, client confidentiel, rôles du
realm ajoutés à l'ID token), avec la configuration ci-dessus en variables d'environnement :

- une gestionnaire sans compte arrive sur son tableau de bord, avec le rôle gestionnaire ;
- un conducteur qui a déjà un compte (même e-mail) le retrouve, et son mot de passe marche toujours ;
- un nouveau conducteur définit son mot de passe de secours ;
- Keycloak arrêté : retour immédiat à l'écran de connexion avec le message, connexion classique possible ;
- Keycloak redémarré : le SSO refonctionne.

## Tests

`SsoControllerTest` (SCRUM-74) joue le parcours complet du navigateur avec un faux fournisseur d'identité
(`FauxFournisseurIdentite` : serveur HTTP local du JDK, ID tokens signés en RS256). Cas couverts :

- la configuration proposée à l'écran de connexion ;
- le départ chez le fournisseur (state, nonce, PKCE, cookie) ;
- la première connexion, qui crée le compte sans inscription ;
- l'échange du code avec le secret et le vérificateur PKCE ;
- un compte existant relié par son e-mail, qui garde son rôle et son mot de passe ;
- les connexions suivantes, qui retrouvent le compte par son `sub` ;
- le retour vers l'application avec un code d'échange.

`SsoSecoursTest` (SCRUM-75) couvre le mode de secours :

- fournisseur en panne au départ, renvoyé à l'écran de connexion avec la raison ;
- fournisseur qui tombe en panne après une connexion réussie, détecté avant d'y envoyer l'utilisateur, puis SSO qui
  refonctionne à son retour ;
- fournisseur trop lent, échec au bout du délai sans bloquer ;
- panne entre le départ et le retour, sans compte créé ;
- connexion classique qui fonctionne pendant la panne ;
- compte créé par SSO qui définit un mot de passe de secours puis se connecte sans SSO ;
- mot de passe de secours qui ne se change ensuite qu'avec l'ancien ;
- compte avec mot de passe qui doit toujours donner l'ancien.

`SsoInactifTest` vérifie le cas par défaut : sans configuration, le SSO n'est pas proposé et ses adresses renvoient à la
connexion classique.

`SsoIntegrationTest` (SCRUM-76) teste le SSO de bout en bout contre le faux fournisseur, avec un claim de rôles
configuré. Après chaque refus, aucun compte n'est créé ni relié.

- **Critère d'acceptation** : un gestionnaire de l'annuaire (`groups` contient `parking-gestion`) se connecte et
  accède tout de suite à son écran (`/api/allocations`), sans inscription. Un agent arrive avec le rôle agent. La
  session SSO se ferme comme une autre.
- **ID token refusé** : signé par une clé inconnue, non signé (`alg: none`), d'un autre émetteur, pour une autre
  application, expiré, sans expiration, ou portant le nonce d'une autre demande.
- **Demande refusée** :
  - retour sans le cookie du navigateur, ou avec le cookie d'une autre demande (connexion forcée) : le code n'est même
    pas présenté au fournisseur ;
  - demande rejouée, ou expirée après 10 minutes ;
  - refus chez le fournisseur (`error=access_denied`) ;
  - code délivré pour le défi PKCE d'une autre demande ;
  - fournisseur qui annonce un autre émetteur.
- **Compte non reconnu** :
  - e-mail non vérifié, qui ne relie pas le compte existant de cet e-mail ;
  - ID token sans e-mail ;
  - compte déjà relié à un autre compte professionnel.
- **Code d'échange** : il ne sert qu'une fois, expire au bout d'une minute, et un code inventé est refusé.
- **Journal** : ni le secret de l'application ni les jetons n'y apparaissent.

`SsoServiceTest` couvre le rôle d'un nouveau compte (claim simple, imbriqué ou absent), le défi PKCE (exemple de la
RFC 7636) et la configuration complète ou non.
