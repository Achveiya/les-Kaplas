# les-Kaplas

[![Tests](https://github.com/Achveiya/les-Kaplas/actions/workflows/tests.yml/badge.svg?branch=develop)](https://github.com/Achveiya/les-Kaplas/actions/workflows/tests.yml)


Park & See est une plateforme de gestion du stationnement urbain développée pour moderniser la gestion des parkings publics d'une agglomération française : suivi en temps réel de l'occupation, identification des véhicules, contrôle du paiement, et interfaces dédiées aux usagers comme aux agents de contrôle.

Développé en équipe selon la méthode **Agile/Scrum** dans le cadre de la **Chaire Agile Testing - ESIEE 2026** (Capgemini).

##  Objectif du projet

**Phase 1 (périmètre de ce projet)** - Stationnement en parkings publics :

- Suivi en temps réel de l'occupation des places de parking.
- Identification des véhicules stationnés (type, immatriculation).
- Contrôle du paiement du stationnement.
- Interface usager pour le paiement et le suivi.
- Interface fixe et mobile pour les contrôleurs (agents de la mairie & police municipale).

> La Phase 2 (stationnement sur voirie) n'est pas dans le périmètre de développement de ce projet : elle est préparée dans la [roadmap](docs/roadmap.md) et le plan de [zone pilote](docs/zone-pilote.md).

##  Fonctionnalités clés

###  Fonctionnalités visées (Sprint 1)

- [x] Localisation des places disponibles en temps réel (carte, infos du parking, plan des places)
- [x] Paiement du stationnement depuis l'interface usager (paiement simulé, aucun débit réel)
- [x] Confirmation de paiement et reçu
- [x] Consultation du statut de paiement d'un véhicule par plaque d'immatriculation (agent)
- [x] Identification du type de véhicule stationné (affiché à l'agent lors du contrôle)
- [x] Vue d'occupation en temps réel des parkings (agent) : tableau de bord de l'agent (US11, livré au Sprint 2)

Livré en plus au Sprint 1 :

- Dimensions de la place et place adaptée ou non au véhicule
- Alerte avant l'expiration du stationnement et prolongation payante
- Compte conducteur : inscription, connexion, « Mon compte », liste des paiements
- Compte agent : écran de contrôle réservé aux agents

### Sprint 2 (en cours)

- [x] Verbalisation d'un véhicule par l'agent, enregistrée puis transmise à une API de verbalisation à distance simulée (US13)
- [x] Historique des infractions d'une zone (agent) : liste filtrable et regroupement par zone (US14)
- [x] Suivi de l'occupation dans le temps (gestionnaire) : relevé tous les quarts d'heure, graphique d'évolution filtré par parking et par période, et historique de chaque place (US12)

### Sprint 3

- [x] Suivi de l'occupation dans le temps pour le gestionnaire (US12), règles d'accès par zone (US14), connexion SSO (US15), synchronisation avec le calendrier professionnel (SCRUM-34)
- [x] Retours des enseignants : **réservation payée d'avance** (annulation remboursée jusqu'à 30 min avant l'arrivée, sinon conservée), **photo de preuve** jointe à l'amende par l'agent
- [x] Parcours plus cohérent : choix du **gabarit du véhicule** avant de chercher (Petit, Moyen… comme Zenpark), un seul bouton « Réserver » (maintenant / plus tard), arrivée sans repayer, statut « À venir »
- [x] Écrans de l'agent simplifiés : un seul champ « Contrôler », résultat neutre avec tolérance de 10 min (« Dépassement léger »)
- [x] Tableau de bord analytique du gestionnaire : taux d'occupation moyen, pics d'affluence et taux d'infractions,
  par période et par parking, en graphiques (US13 du Jira, [docs/tableau-de-bord-analytique.md](docs/tableau-de-bord-analytique.md))

*(Cette liste suit le backlog produit dans Jira.)*

## ⚙️ Stack technique

| Couche | Technologie |
|---|---|
| Frontend | React 18, Vite, React Router ; carte Leaflet sur fonds OpenStreetMap |
| Backend | Java 17, Spring Boot 3.5 (Spring Web, Spring Data JPA) |
| Persistance | JPA / Hibernate ; PostgreSQL, ou H2 en mémoire avec le profil `local` (développement, démo, tests) |
| API | REST, JSON |
| Sécurité | Mots de passe hachés avec BCrypt ; sessions par jeton (`Authorization: Bearer`) ; contrôle réservé au rôle agent |
| Tests | JUnit 5 et MockMvc (248 tests backend) |
| Gestion de version | Git, GitHub |
| CI/CD | GitHub Actions : tests backend et frontend à chaque push et pull request, et à la demande (« Run workflow ») ; couverture JaCoCo |
| Gestion de projet | Jira (Scrum/Agile) |
| Communication | Teams |

##  Méthodologie de gestion de projet

Ce projet est piloté en **Scrum** sur 3 sprints, avec démo + rétrospective à la fin de chacun :

| Sprint | Sprint Planning | Démo + Rétro |
|---|---|---|
| Sprint 1 | 25/09 | 09/10 |
| Sprint 2 | 09/10 | 23/10 |
| Sprint 3 | 23/10 | 06/11 |

**Soutenance finale : 17/11**

- **Backlog, sprints et user stories** : suivis dans Jira (équipe 5).
- **Story mapping** : axe narratif Usager (Trouver une place → Payer mon parking → Reprendre la route) / Agent (Contrôler la conformité → Suivre l'occupation → Verbaliser).
- **Estimation** : story points (suite de Fibonacci) via poker planning.
- **Definition of Done** : voir section dédiée ci-dessous.

##  Équipe de développement - Équipe 5

| Nom | Rôle |
|---|---|
| Achveiya Appudurai | Développeuse |
| Guillaume Derville | Scrum Master 2 |
| Daniel Murugarajah | Développeur |
| Mélissa Tefit | Développeuse full stack |
| Léo Wimart | Scrum Master 1 |


##  Liens utiles

- Backlog & Sprint Board (Jira) : *[lien à ajouter]*
- Canal Teams équipe 5 : *[lien à ajouter]*
- Maquettes des écrans et schéma du parcours : dossier [docs/ux-ui/](docs/ux-ui/)
- Toute la documentation : [docs/README.md](docs/README.md)

##  Installation & démarrage

### Prérequis

- Node.js (pour le frontend React)
- Un **JDK** 17 pour le backend Spring Boot : un JRE seul ne suffit pas. Vérifier avec `javac -version` ; sous Fedora : `sudo dnf install java-17-openjdk-devel`
- Maven n'est **pas** à installer : le dépôt fournit le Maven Wrapper (`./mvnw`), qui télécharge la bonne version au premier lancement
- PostgreSQL (facultatif en dev : le profil `local` utilise une base en mémoire)

### Frontend (React)

```bash
cd frontend
npm install
npm run dev
```

### Backend (Spring Boot)

```bash
cd backend
./mvnw spring-boot:run      # profil local par défaut : base en mémoire + données de test
./mvnw test                 # lancer les tests
```

Sous Windows, utiliser `mvnw.cmd` à la place de `./mvnw` (dans PowerShell, `./mvnw` fonctionne aussi).

`spring-boot:run` active le profil `local` par défaut (propriété `spring-boot.run.profiles` du `pom.xml`). Pour
démarrer sur PostgreSQL : `./mvnw spring-boot:run "-Dspring-boot.run.profiles=default"` (les guillemets sont
nécessaires dans PowerShell).

Si la compilation échoue avec `release version 17 not supported` ou `No compiler is provided`, le Java utilisé
est un JRE. Pointer vers un JDK, par exemple : `JAVA_HOME=/usr/lib/jvm/java-17-openjdk ./mvnw spring-boot:run`.

Le backend répond sur `http://localhost:8080` et le frontend sur `http://localhost:3000`. En développement, le
frontend relaie les appels `/api` vers le backend (voir `frontend/vite.config.js`) : il n'y a rien à configurer.

### Base de données

- **Profil `local` (recommandé pour développer et pour la démo)** : base H2 en mémoire, sans installation. Elle est
  créée et remplie avec les données de test à chaque démarrage, et disparaît à l'arrêt du serveur. Console :
  `http://localhost:8080/h2-console` (JDBC URL `jdbc:h2:mem:parkandsee`, utilisateur `sa`, sans mot de passe).
- **PostgreSQL** (`./mvnw spring-boot:run "-Dspring-boot.run.profiles=default"`, ou le jar construit) :
  1. Créer une base locale (ex. `parkandsee_db`).
  2. Donner l'adresse et les identifiants par les variables d'environnement `DB_URL`, `DB_USER` et `DB_PASSWORD`
     (valeurs par défaut dans `backend/src/main/resources/application.properties`).
  3. Hibernate crée et met à jour les tables à partir des entités (`ddl-auto`) : il n'y a pas de script SQL.

### Comptes de démonstration

Avec le profil `local`, ces comptes existent dans les données de test (mot de passe : voir
[docs/authentification-us16.md](docs/authentification-us16.md)) :

| Profil | E-mail | Arrive sur |
|---|---|---|
| Conducteur | `camille.martin@example.com` | La carte des parkings |
| Agent de contrôle | `sami.durand@example.com` | Son tableau de bord (occupation, véhicules à contrôler) |
| Gestionnaire | `nathalie.roux@example.com` | Le suivi de l'occupation (US12), puis les onglets « Statistiques » (tableau de bord analytique), « Allocations » (SCRUM-26), « Contrôle » et « Historique » |

« Continuer sans compte » permet aussi de parcourir l'application sans se connecter. Les plaques à essayer pour le
contrôle sont dans [docs/controle-us10.md](docs/controle-us10.md).

Pour montrer la réservation payée d'avance (compte conducteur) : carte → « Votre véhicule » (gabarit) → « Choisir »
→ une place libre → « Plus tard » → « Réserver » → créneau → récapitulatif avec « Annulation gratuite jusqu'à … » →
« Payer et réserver ». Sur « Ma réservation » : « Je suis arrivé » (à partir de 15 min avant) démarre le
stationnement sans repayer ; « Annuler » rembourse jusqu'à 30 min avant l'arrivée. Une réservation non honorée
expire d'elle-même 15 minutes après le début du créneau, sans remboursement : un traitement planifié du serveur
libère la place (toutes les minutes, réglable par `parkandsee.reservation.expiration.delai-ms`). Le détail est dans
[docs/reservation-us5.md](docs/reservation-us5.md).

## Structure du dépôt

```
les-Kaplas/
├── README.md                    # Ce fichier : présentation, installation, organisation
│
├── frontend/                    # Application React : ce que voient l'usager et l'agent
│   ├── package.json             # Dépendances et commandes (npm run dev, npm run build)
│   ├── vite.config.js           # Serveur de développement (port 3000) et relais de /api vers le backend
│   ├── index.html               # Page qui charge l'application
│   └── src/
│       ├── main.jsx             # Point d'entrée
│       ├── App.jsx              # Les routes : quelle adresse ouvre quel écran
│       ├── api.js               # Appels à l'API (parkings, places, paiement, stationnement) et données de secours
│       ├── session.js           # Compte et session : inscription, connexion, déconnexion, jeton
│       ├── controle.js          # Appel de contrôle d'une plaque (agent)
│       ├── theme.js             # Couleurs partagées par tous les écrans
│       ├── pages/               # Un fichier par écran (voir pages/README.md)
│       │   ├── Connexion.jsx, Inscription.jsx, MonCompte.jsx
│       │   ├── CarteRecherche.jsx, InfosParking.jsx, ChoisirPlace.jsx
│       │   ├── Paiement.jsx, Confirmation.jsx
│       │   ├── StationnementActif.jsx, Prolongation.jsx
│       │   ├── ControleVerification.jsx, ControleResultat.jsx
│       │   ├── AccueilAgent.jsx (tableau de bord de l'agent)
│       │   ├── Verbalisation.jsx, VerbalisationResultat.jsx
│       │   ├── HistoriqueInfractions.jsx
│       │   ├── SuiviOccupation.jsx (évolution de l'occupation, gestionnaire)
│       │   └── TableauDeBordAnalytique.jsx (gestionnaire)
│       ├── components/          # Éléments réutilisés par plusieurs écrans (plan des places, mise en page...)
│       └── hooks/               # Fonctions React partagées (téléphone ou ordinateur)
│
├── backend/                     # API Spring Boot (Java) : les règles et les données
│   ├── pom.xml                  # Dépendances et configuration Maven
│   ├── mvnw, mvnw.cmd           # Maven Wrapper : lance Maven sans l'installer
│   └── src/
│       ├── main/java/fr/kaplas/parkandsee/
│       │   ├── ParkAndSeeApplication.java   # Démarrage de l'application
│       │   ├── DonneesDeTest.java           # Données d'exemple chargées avec le profil local
│       │   ├── ConfigurationSecurite.java   # Hachage des mots de passe (BCrypt)
│       │   ├── domain/          # Les entités, une par table : Parking, Zone, Place, Vehicule,
│       │   │                    #   Utilisateur, Stationnement, Paiement, SessionUtilisateur, Infraction,
│       │   │                    #   ReleveOccupation
│       │   ├── repository/      # Lecture et écriture en base (Spring Data JPA)
│       │   ├── service/         # Les règles métier : disponibilité, paiement, stationnement,
│       │   │                    #   authentification, contrôle
│       │   └── web/             # Les routes de l'API (contrôleurs)
│       │       └── dto/         # Les formats des requêtes et des réponses
│       ├── main/resources/
│       │   ├── application.properties        # Configuration par défaut (PostgreSQL)
│       │   └── application-local.properties  # Profil local : base H2 en mémoire
│       └── test/java/fr/kaplas/parkandsee/web/   # Tests de l'API, une classe par contrôleur
│
├── docs/                        # Documentation (index : docs/README.md)
│   ├── besoins.pdf, bdd.pdf     # Expression des besoins, modélisation de la base
│   ├── ux-ui/                   # Design UX/UI, maquettes des écrans, schéma du parcours
│   ├── modele-donnees-us1.md    # Modèle de données et API de disponibilité
│   ├── paiement-us2.md          # Paiement simulé et prolongation
│   ├── authentification-us16.md # Comptes, connexion, sessions
│   ├── controle-us10.md         # Contrôle d'un véhicule par sa plaque
│   ├── accueil-agent-us11.md    # Tableau de bord de l'agent (occupation, véhicules à contrôler)
│   ├── verbalisation-us13.md    # Verbalisation et API de verbalisation à distance (simulée)
│   ├── infractions-us14.md      # Historique des infractions par zone
│   ├── occupation-us12.md       # Suivi de l'occupation dans le temps (gestionnaire)
│   └── tableau-de-bord-analytique.md # Tableau de bord analytique du gestionnaire (US13 du Jira)
│
└── demo/
    └── plan-parking/            # Prototype Python du plan de parking, à l'origine de l'écran « Choisir une place »
```

### Comment une demande traverse le code

Exemple : le conducteur ouvre le plan d'un parking.

1. `frontend/src/pages/ChoisirPlace.jsx` affiche l'écran et demande les places avec `fetchPlaces` (`api.js`).
2. L'appel `GET /api/zones/{id}/places` arrive dans `backend/.../web/DisponibiliteController.java`.
3. Le contrôleur délègue à `service/DisponibiliteService.java`, qui applique les règles.
4. Le service lit la base par `repository/PlaceRepository.java`, qui renvoie des entités `domain/Place.java`.
5. La réponse repart au format décrit dans `web/dto/PlaceDto.java`, et l'écran l'affiche.

Tous les écrans suivent ce chemin : **page → api.js → contrôleur → service → repository → entité**.

### Les routes de l'API

| Routes | Rôle | Détail |
|---|---|---|
| `/api/parkings`, `/api/zones`, `/api/places`, `/api/vehicule`, `/api/gabarits` | Disponibilité, plan, dimensions, gabarit du véhicule | [docs/modele-donnees-us1.md](docs/modele-donnees-us1.md) |
| `/api/paiements` | Paiement et prolongation | [docs/paiement-us2.md](docs/paiement-us2.md) |
| `/api/reservations` | Réservation payée d'avance, annulation (remboursement), arrivée | [docs/reservation-us5.md](docs/reservation-us5.md) |
| `/api/stationnements` | Suivi du stationnement en cours et alerte d'expiration | Commentaires de `StationnementController.java` |
| `/api/auth` | Inscription, connexion, compte | [docs/authentification-us16.md](docs/authentification-us16.md) |
| `/api/controle` | Contrôle d'une plaque par un agent | [docs/controle-us10.md](docs/controle-us10.md) |
| `/api/agent/tableau-de-bord` | Accueil de l'agent : sa journée, véhicules à contrôler, occupation | [docs/accueil-agent-us11.md](docs/accueil-agent-us11.md) |
| `/api/infractions` | Verbalisation, photo de preuve et envoi à l'API distante simulée (agent) | [docs/verbalisation-us13.md](docs/verbalisation-us13.md) |
| `/api/infractions`, `/api/infractions/par-zone` | Historique des infractions, filtré ou regroupé par zone (agent) | [docs/infractions-us14.md](docs/infractions-us14.md) |
| `/api/gestionnaire/occupation` | Évolution de l'occupation d'un parking sur une période (gestionnaire) | [docs/occupation-us12.md](docs/occupation-us12.md) |
| `/api/gestionnaire/places/{id}/historique` | Statuts successifs d'une place sur une période (gestionnaire) | [docs/occupation-us12.md](docs/occupation-us12.md) |
| `/api/calendrier` | Calendrier professionnel : connexion, flux iCalendar des réservations, fichier `.ics` | [docs/calendrier-pro-scrum34.md](docs/calendrier-pro-scrum34.md) |
| `/api/statistiques/tableau-de-bord` | Tableau de bord analytique : occupation, pics d'affluence, infractions par période (gestionnaire) | [docs/tableau-de-bord-analytique.md](docs/tableau-de-bord-analytique.md) |

##  Workflow Git

- Branche `main` : version stable / production.
- Branche `develop` : intégration continue des fonctionnalités.
- Une branche par user story : `feat/us1-localiser-place`, `feat/us8-verbaliser`, etc.
- Chaque fonctionnalité est développée sur sa branche, testée, puis fusionnée dans `develop` via une Pull Request revue par un pair.
- À la fin de chaque sprint, `develop` est fusionnée dans `main` par une Pull Request.

##  Definition of Done (DoD)

- Code développé et versionné sur GitHub (branche dédiée, Pull Request faite).
- Revue de code effectuée par un pair.
- Tests unitaires écrits et passants.
- Fonctionnalité testée manuellement sur l'environnement de dev.
- Critères d'acceptation de la user story validés.
- Pas de régression sur les fonctionnalités existantes.


##  Contexte du projet

Projet réalisé dans le cadre de la **Chaire Agile Testing - ESIEE 2026**, en partenariat avec Capgemini. Votre société a remporté un appel d'offre public lancé par une grande agglomération française pour moderniser la gestion du stationnement urbain.