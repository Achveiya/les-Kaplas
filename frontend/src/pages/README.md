# Répartition des écrans (Sprint 1) — Park & See

Chaque fichier `.jsx` de ce dossier contient un **commentaire en tête** avec :
- la User Story et le/la responsable
- un lien vers la maquette de référence (même canvas, artboard différent)
- les endpoints API à utiliser
- les critères d'acceptation
- un **prompt prêt à copier-coller** pour une IA (utile si tu codes avec l'aide de Claude/Copilot/etc.)

Personne n'a à écrire le code de quelqu'un d'autre : chacun ouvre **son** fichier, lit le commentaire, et implémente selon les critères d'acceptation — le prompt IA est là si tu veux de l'aide pour démarrer plus vite.

Maquette complète (11 écrans, parcours cliquable) :
https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT

| Fichier | User Story | Responsable | Statut |
|---|---|---|---|
| `CarteRecherche.jsx` | US1 | Mélissa Tefit | ✅ maquette validée |
| `FichePlace.jsx` | US1 / US3 | Mélissa Tefit / Léo Wimart | ✅ maquette validée |
| `Connexion.jsx` | US16 | Achveiya Appudurai | ❌ à faire |
| `Paiement.jsx` | US2 | Léo Wimart | ❌ à faire |
| `Confirmation.jsx` | US2 | Léo Wimart | ❌ à faire |
| `StationnementActif.jsx` | US4 | Guillaume Derville | ❌ à faire |
| `Prolongation.jsx` | US17 | Guillaume Derville | ❌ à faire |
| `ControleVerification.jsx` | US10 | Achveiya Appudurai | ❌ à faire |
| `ControleResultat.jsx` | US10 | Achveiya Appudurai | ❌ à faire |
| `PlanParking.jsx` | US6 | Daniel Murugarajah | ❌ à faire |

**Règle simple pour éviter les conflits Git :** chacun travaille sur sa propre branche (`feat/usX-nom-de-la-tache`, comme prévu dans le README du dépôt) et ne modifie que son propre fichier tant que ce n'est pas mergé. Si deux fichiers doivent se parler (ex. `Paiement.jsx` a besoin de `stationnementId`), on en discute au Daily plutôt que de modifier le fichier d'un(e) autre directement.
