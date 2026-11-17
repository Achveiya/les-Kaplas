# Documentation de Park & See

## Cadrage

| Document | Contenu |
|---|---|
| [besoins.pdf](besoins.pdf) | Présentation du projet et expression des besoins |
| [bdd.pdf](bdd.pdf) | Modélisation des données : architecture de la base de données |
| [ux-ui/design-ux-ui.pdf](ux-ui/design-ux-ui.pdf) | Design UX/UI : contenu, identité visuelle et écrans |

## Maquettes (dossier [ux-ui/](ux-ui/))

| Fichier | Contenu |
|---|---|
| [parcours-ecrans.png](ux-ui/parcours-ecrans.png) | Schéma du parcours : les écrans et le passage de l'un à l'autre |
| [park-and-see-maquette.excalidraw](ux-ui/park-and-see-maquette.excalidraw) | Source modifiable du schéma (à ouvrir sur excalidraw.com) |
| `maquette-01-connexion.png` à `maquette-11-plan-parking.png` | Maquettes des 11 écrans, au format téléphone |
| [prototype-plan-parking.jpeg](ux-ui/prototype-plan-parking.jpeg) | Capture du prototype du plan de parking (voir `demo/plan-parking/`) |

## Roadmap

| Document | Contenu |
|---|---|
| [roadmap.md](roadmap.md) | Phases 1 à 3 : ce qui est livré (sprints 1 à 3), la voirie, la généralisation |
| [zone-pilote.md](zone-pilote.md) | Préparation de la zone pilote de la phase 2 et extension des règles locales |

## Documentation technique

| Document | Contenu |
|---|---|
| [modele-donnees-us1.md](modele-donnees-us1.md) | Modèle de données et API de disponibilité (US1, US3) |
| [paiement-us2.md](paiement-us2.md) | Paiement simulé et prolongation payante (US2, US17) |
| [authentification-us16.md](authentification-us16.md) | Comptes, connexion et sessions (US16) |
| [controle-us10.md](controle-us10.md) | Contrôle d'un véhicule par sa plaque (US10) |
| [accueil-agent-us11.md](accueil-agent-us11.md) | Tableau de bord de l'agent : sa journée, véhicules à contrôler, occupation en temps réel (US11) |
| [verbalisation-us13.md](verbalisation-us13.md) | Verbalisation d'un véhicule et envoi à l'API de verbalisation à distance simulée (US13) |
| [infractions-us14.md](infractions-us14.md) | Historique des infractions par zone : table, API, écran de l'agent (US14) |
| [reservation-us5.md](reservation-us5.md) | Réservation d'une place à l'avance (US5) |
| [tableau-de-bord-analytique.md](tableau-de-bord-analytique.md) | Tableau de bord analytique du gestionnaire : occupation moyenne, pics d'affluence, taux d'infractions par période (US13 du Jira) |
| [tests-bout-en-bout.md](tests-bout-en-bout.md) | Tests de bout en bout Playwright : parcours dans un vrai navigateur, dans la CI |
| [mutation-testing.md](mutation-testing.md) | Mutation testing (PIT) : score avant/après et bugs que les tests laissaient passer |
| [tests-acceptation.md](tests-acceptation.md) | Tests d'acceptation Cucumber : critères des user stories en Gherkin français, exécutés à chaque build |
| [amendes.md](amendes.md) | Paiement des amendes par le conducteur (avis, paiement en ligne, Stripe en mode test) |
| [allocation-places.md](allocation-places.md) | Allocation des places aux employés par le gestionnaire : API, notification, écran (Jira SCRUM-26) |
| [occupation-us12.md](occupation-us12.md) | Suivi de l'occupation dans le temps (gestionnaire) : historisation, API, graphique d'évolution (US12) |
| [sso-us15.md](sso-us15.md) | Connexion par le compte professionnel (SSO OpenID Connect) : parcours, configuration, sécurité, API (US15, Jira SCRUM-30) |
| [calendrier-pro-scrum34.md](calendrier-pro-scrum34.md) | Synchronisation des réservations avec le calendrier professionnel : abonnement iCalendar, API, écrans (Jira SCRUM-34) |
