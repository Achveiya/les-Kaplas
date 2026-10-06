# les-Kaplas


Park & See est une plateforme de gestion du stationnement urbain développée pour moderniser la gestion des parkings publics d'une agglomération française : suivi en temps réel de l'occupation, identification des véhicules, contrôle du paiement, et interfaces dédiées aux usagers comme aux agents de contrôle.

Développé en équipe selon la méthode **Agile/Scrum** dans le cadre de la **Chaire Agile Testing - ESIEE 2026** (Capgemini).

##  Objectif du projet

**Phase 1 (périmètre de ce projet)** - Stationnement en parkings publics :

- Suivi en temps réel de l'occupation des places de parking.
- Identification des véhicules stationnés (type, immatriculation).
- Contrôle du paiement du stationnement.
- Interface usager pour le paiement et le suivi.
- Interface fixe et mobile pour les contrôleurs (agents de la mairie & police municipale).

> La Phase 2 (stationnement sur voirie) n'est pas dans le périmètre de développement de ce projet - mentionnée uniquement pour la roadmap d'évolution.

##  Fonctionnalités clés

###  Fonctionnalités visées (Sprint 1)

- [ ] Localisation des places disponibles en temps réel
- [ ] Paiement du stationnement depuis l'interface usager
- [ ] Confirmation de paiement
- [ ] Consultation du statut de paiement d'un véhicule par plaque d'immatriculation (agent)
- [ ] Vue d'occupation en temps réel des parkings (agent)
- [ ] Identification du type de véhicule stationné

*(À cocher au fur et à mesure de l'avancement des sprints — cette liste suit le backlog produit dans Jira.)*

## ⚙️ Stack technique

| Couche | Technologie |
|---|---|
| Frontend | React |
| Backend | Java, Spring Boot |
| Persistance | JPA / Hibernate, PostgreSQL |
| API | REST API |
| Gestion de version | Git, GitHub |
| CI/CD | GitHub Actions |
| Assistance au développement | GitHub Copilot |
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
| Achveiya Appudurai | *(à préciser)* |
| Guillaume Derville | *(à préciser)* |
| Daniel Murugarajah | *(à préciser)* |
| Mélissa Tefit | *(à préciser)* |
| Léo Wimart | *(à préciser)* |


##  Liens utiles

- Backlog & Sprint Board (Jira) : *[lien à ajouter]*
- Canal Teams équipe 5 : *[lien à ajouter]*
- Maquettes (Figma) : *[lien à ajouter, si utilisé]*

##  Installation & démarrage

### Prérequis

- Node.js (pour le frontend React)
- Un **JDK** 17+ pour le backend Spring Boot : un JRE seul ne suffit pas. Vérifier avec `javac -version` ; sous Fedora : `sudo dnf install java-21-openjdk-devel`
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
./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # base en mémoire + données de test
./mvnw test                                               # lancer les tests
```

Sous Windows, utiliser `mvnw.cmd` à la place de `./mvnw`.

Si la compilation échoue avec `release version 17 not supported` ou `No compiler is provided`, le Java utilisé
est un JRE. Pointer vers un JDK, par exemple : `JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./mvnw spring-boot:run`.

### Base de données

1. Créer une base PostgreSQL locale (ex. `parkandsee_db`).
2. Configurer les identifiants dans `backend/src/main/resources/application.properties`.
3. Les migrations/schémas sont gérés via JPA/Hibernate (`ddl-auto` en dev).

L'application backend sera accessible sur `http://localhost:8080` et le frontend sur `http://localhost:3000` (à ajuster selon la configuration retenue).

## Structure du dépôt (proposée)

```
park-and-see/
├── frontend/          # Application React (usager + interface agent)
├── backend/           # API Spring Boot (Java)
│   ├── src/main/java/ # Code source
│   └── src/main/resources/
├── docs/              # Documentation technique, DoD, critères d'acceptation
├── .github/
│   └── workflows/     # Pipelines GitHub Actions (CI/CD)
└── README.md
```

##  Workflow Git

- Branche `main` : version stable / production.
- Branche `develop` : intégration continue des fonctionnalités.
- Une branche par user story : `feat/us1-localiser-place`, `feat/us8-verbaliser`, etc.
- Chaque fonctionnalité est développée sur sa branche, testée, puis fusionnée dans `develop` via une Pull Request revue par un pair.
- Un `release/x.x` est créé pour préparer chaque démo de fin de sprint.

##  Definition of Done (DoD)

- Code développé et versionné sur GitHub (branche dédiée, Pull Request faite).
- Revue de code effectuée par un pair.
- Tests unitaires écrits et passants.
- Fonctionnalité testée manuellement sur l'environnement de dev.
- Critères d'acceptation de la user story validés.
- Pas de régression sur les fonctionnalités existantes.


##  Contexte du projet

Projet réalisé dans le cadre de la **Chaire Agile Testing - ESIEE 2026**, en partenariat avec Capgemini. Votre société a remporté un appel d'offre public lancé par une grande agglomération française pour moderniser la gestion du stationnement urbain.