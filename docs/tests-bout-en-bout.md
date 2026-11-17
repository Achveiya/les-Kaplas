# Tests de bout en bout (Playwright)

Un vrai navigateur parcourt l'application lancée (frontend + backend sur une base de démo neuve), comme un
utilisateur. Dossier `e2e/`, lancés dans GitHub Actions à chaque push (job « Bout en bout »).

| Parcours | Ce qui est vérifié |
|---|---|
| Invité | « Continuer sans compte » mène à la carte, avec le choix du véhicule |
| Connexion | le formulaire connecte le gestionnaire et l'envoie sur le suivi de l'occupation |
| Réservation | paiement d'avance, « Annulation gratuite jusqu'à … », statut « À venir », annulation remboursée |
| Amende | le conducteur voit « amende à payer » et la paie |
| Agent | contrôle d'un véhicule en règle et d'un véhicule en infraction |
| Sécurité | une route du gestionnaire : 403 pour un conducteur, 401 sans session |

En local : lancer le backend et le frontend, puis `cd e2e && npm ci && npx playwright test` (utilise le Chrome
installé). Ces parcours complètent la pyramide : tests unitaires, tests d'API (MockMvc), tests d'acceptation
(Cucumber), bout en bout (Playwright).
