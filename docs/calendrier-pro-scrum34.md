# Synchronisation avec le calendrier professionnel (Jira SCRUM-34)

Responsable : Mélissa Tefit. Sous-tâches : SCRUM-77 (connexion au calendrier) et SCRUM-78 (événement créé à la réservation).

> En tant que gestionnaire ou employé, je souhaite synchroniser mes réservations de place avec mon calendrier
> professionnel, afin d'organiser mes déplacements sans double saisie.

## Principe : un abonnement iCalendar

L'utilisateur connecte son calendrier une fois, depuis **Mon compte → Calendrier professionnel**. Il reçoit une
adresse d'abonnement secrète (`/api/calendrier/flux/<jeton>.ics`). Il l'ajoute à son calendrier en un clic (boutons
Google Agenda et Outlook) ou en la collant (« S'abonner à un calendrier », « Ajouter depuis une URL »).

Ensuite, le calendrier relit cette adresse régulièrement. Le flux est recalculé à chaque lecture à partir de la base :

- une réservation faite dans l'application apparaît dans le calendrier, sans rien ressaisir ;
- une réservation annulée ou expirée met à jour **le même** événement (même `UID`, `SEQUENCE` qui augmente,
  `STATUS:CANCELLED`) au lieu d'en créer un second ;
- les places attribuées à un employé par le gestionnaire (SCRUM-26) y figurent aussi, et une allocation révoquée
  passe en « Retirée ».

C'est le format standard (RFC 5545) lu par Google Agenda, Outlook, Apple Calendrier et Thunderbird. C'est aussi le
mécanisme de l'« adresse secrète au format iCal » de Google Agenda.

### Pourquoi pas OAuth (connexion au compte Google ou Microsoft)

Écrire directement dans l'agenda par l'API Google Calendar ou Microsoft Graph demande de déclarer l'application
chez Google et chez Microsoft (identifiants client, écran de consentement, validation par l'éditeur), et de stocker
des jetons d'accès par utilisateur. Ce n'était pas faisable dans le sprint, pour une story de priorité « Lowest ».
L'abonnement remplit le critère d'acceptation sans compte développeur. Il ne demande aucun droit d'écriture sur
l'agenda de l'utilisateur, ce qui le rend aussi plus sûr. La contrepartie : c'est le calendrier qui décide quand il
relit le flux (de quelques minutes pour Apple ou Thunderbird à quelques heures pour Google).

## Sécurité du lien (SCRUM-77 : stockage sécurisé du jeton)

- Le jeton est aléatoire (256 bits, `SecureRandom`). **Seul son hachage SHA-256 est stocké**
  (`connexion_calendrier.jeton_hash`), comme les jetons de session (US16). Une fuite de la base ne permet pas de
  lire les calendriers.
- L'adresse n'est montrée qu'une fois, à la connexion. « Générer une nouvelle adresse » remplace le jeton : l'ancien
  lien renvoie aussitôt 404. « Déconnecter » supprime la connexion.
- Le flux ne contient que les réservations et allocations **du compte**, terminées depuis moins de 30 jours.

## API

| Méthode | Adresse | Rôle |
|---|---|---|
| GET | `/api/calendrier` | État : `{ connecte, fournisseur, connecteLe, derniereSynchroLe }` |
| POST | `/api/calendrier` | Connecte ou reconnecte : `{ fournisseur }` (`GOOGLE`, `OUTLOOK`, `APPLE`, `AUTRE`). 201, avec `adresseFlux` (une seule fois) |
| DELETE | `/api/calendrier` | Déconnecte. 204 |
| GET | `/api/calendrier/flux/{jeton}.ics` | Le flux iCalendar, **sans** en-tête `Authorization` (c'est le jeton qui protège). 404 en texte si le jeton est inconnu |
| GET | `/api/calendrier/reservations/{id}.ics` | Une réservation du compte en fichier `.ics` à ouvrir (bouton « Ajouter à mon calendrier ») |

Les routes autres que le flux demandent une session (401 sans jeton). Erreurs `{ code, message }` :
`FOURNISSEUR_REQUIS` (400), `RESERVATION_INCONNUE` (404, y compris pour la réservation d'un autre compte).

`derniereSynchroLe` est la dernière lecture du flux par le calendrier : l'écran l'affiche pour montrer que la
synchronisation marche.

## Contenu d'un événement

| Champ | Valeur |
|---|---|
| `UID` | `reservation-<id>@parkandsee.kaplas.fr` (ou `allocation-<id>`), stable |
| `SUMMARY` | « Place C01 réservée · Parking Gare Centrale », précédé de « Annulée · » ou « Expirée · » |
| `DTSTART` / `DTEND` | Le créneau réservé, converti en UTC (fuseau `parkandsee.calendrier.fuseau`, Europe/Paris par défaut) |
| `LOCATION`, `GEO` | Nom et adresse du parking, coordonnées (itinéraire depuis l'agenda) |
| `DESCRIPTION` | Référence, zone, niveau, véhicule, limite de présentation |
| `VALARM` | Rappel 15 minutes avant, pour une réservation en cours |

Les lignes longues sont pliées à 75 octets sans couper un caractère accentué (norme RFC 5545).

## Écrans

- **Mon compte → Calendrier professionnel** (`components/CalendrierPro.jsx`) : choix du calendrier, connexion,
  adresse avec bouton d'ajout et bouton « Copier », puis état (calendrier, date de connexion, dernière
  synchronisation), « Générer une nouvelle adresse » et « Déconnecter ».
- **Détail d'une réservation en cours** (`pages/ReservationDetail.jsx`) : « Ajouter à mon calendrier » télécharge le
  fichier `.ics` de cette réservation, avec un lien vers la synchronisation automatique.

## Démo

Google Agenda et Outlook en ligne vont chercher l'adresse **depuis Internet** : ils ne peuvent pas lire un serveur
lancé sur `localhost`. Pour la démo en local :

1. Se connecter (`camille.martin@example.com`), réserver une place.
2. Mon compte → Calendrier professionnel → choisir « Apple Calendrier » ou « Autre », Connecter, Copier l'adresse.
3. L'ajouter dans Thunderbird, GNOME Agenda ou Apple Calendrier (« Nouveau calendrier → Sur le réseau / Abonnement »),
   ou simplement l'ouvrir dans le navigateur pour montrer le contenu du flux.
4. Annuler la réservation, actualiser le calendrier : l'événement passe en « Annulée ».
5. Sur le détail d'une réservation, « Ajouter à mon calendrier » télécharge le `.ics`, qui s'ouvre dans n'importe
   quel calendrier.

Une fois le serveur déployé avec une adresse publique, les boutons « Ajouter à Google Agenda » et « Ajouter à
Outlook » fonctionnent directement.

## Tests

`CalendrierControllerTest` (13 tests MockMvc) : accès sans session, connexion et adresse donnée une seule fois,
jeton stocké haché, reconnexion qui invalide l'ancienne adresse, déconnexion, réservation présente dans le flux,
annulation qui met à jour le même événement, isolation entre comptes, allocations d'un employé, fichier `.ics` d'une
réservation. `GenerateurIcsTest` (4 tests) : échappement, pliage à 75 octets avec accents, conversion en UTC (heure
d'hiver et d'été).
