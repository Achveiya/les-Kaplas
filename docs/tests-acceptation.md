# Tests d'acceptation (Cucumber)

Les critères d'acceptation des user stories sont écrits en **Gherkin français** (« Étant donné / Quand / Alors »)
dans `backend/src/test/resources/features/`, et **exécutés automatiquement** contre la vraie API à chaque
`./mvnw test` et dans la CI GitHub Actions. Rapport lisible : `backend/target/cucumber.html` (artefact de la CI).

| User story | Fichier | Scénarios |
|---|---|---|
| US5 · Réserver une place à l'avance (payée à la réservation) | `reservation.feature` | paiement à la réservation, carte refusée, annulation remboursée, annulation tardive non remboursée, arrivée sans repayer |
| SCRUM-34 · Synchroniser avec le calendrier pro | `calendrier.feature` | « Synchronisation réussie » (critère repris mot pour mot de Jira) |
| Payer une amende en ligne | `amendes.feature` | paiement, pas de double paiement |
| SCRUM-65 · Place attribuée à un employé | `allocation.feature` | réservation refusée, place absente des places libres |

Étapes : `backend/src/test/java/fr/kaplas/parkandsee/acceptation/Etapes.java`. Chaque scénario crée ses propres
données (parking, place, conducteur) : aucun scénario ne dépend d'un autre.

Pyramide des tests du projet : tests unitaires (règles : iCalendar, dépenses, redirection), tests d'API MockMvc
(un fichier par contrôleur), tests d'acceptation Cucumber (critères des user stories), parcours de bout en bout
filmés par Playwright (`video/`).
