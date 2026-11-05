# Répartition des écrans (Sprint 1) — Park & See

Chaque fichier `.jsx` de ce dossier contient un **commentaire en tête** avec :
- la User Story et le/la responsable
- l'écran de la maquette de référence (même canvas, artboard différent)
- les endpoints API à utiliser
- les critères d'acceptation

Personne n'a à écrire le code de quelqu'un d'autre : chacun ouvre **son** fichier, lit le commentaire, et implémente selon les critères d'acceptation.

Maquette complète (11 écrans, parcours cliquable) : le lien n'est pas conservé dans le dépôt, le demander à Mélissa.

| Fichier | User Story | Responsable | Statut |
|---|---|---|---|
| `CarteRecherche.jsx` | US1 | Mélissa Tefit | ✅ maquette validée |
| `InfosParking.jsx` | US1 / US3 | Mélissa Tefit | ✅ codé (infos du parking : disponibilité, caractéristiques, tarifs) |
| `Connexion.jsx` | US16 | Mélissa Tefit (repris d'Achveiya Appudurai) | ✅ codé |
| `Inscription.jsx` | US16 | Mélissa Tefit | ✅ codé |
| `MonCompte.jsx` | US16 | Mélissa Tefit | ✅ codé (mes paiements, profil, mot de passe, déconnexion) |
| `Paiement.jsx` | US2 | Mélissa Tefit (repris de Léo Wimart) | ✅ codé (paiement simulé, aucun débit réel ; avec ou sans compte) |
| `Confirmation.jsx` | US2 | Mélissa Tefit (repris de Léo Wimart) | ✅ codé (paiement validé + reçu) |
| `StationnementActif.jsx` | US4 | Mélissa Tefit (repris de Guillaume Derville) | ✅ codé |
| `Reservation.jsx` | US5 | Mélissa Tefit | ✅ codé (choix du créneau, récapitulatif, confirmation) |
| `ReservationDetail.jsx` | US5 | Mélissa Tefit | ✅ codé (référence, temps restant, payer à l'arrivée, annuler) |
| `Prolongation.jsx` | US4 / US17 | Mélissa Tefit (repris de Guillaume Derville) | ✅ codé (durée à ajouter, puis paiement du complément et reçu) |
| `ControleVerification.jsx` | US10 | Mélissa Tefit (repris d'Achveiya Appudurai) | ✅ codé (saisie de la plaque, réservé aux agents) |
| `ControleResultat.jsx` | US10 | Mélissa Tefit (repris d'Achveiya Appudurai) | ✅ codé (en règle / en infraction / véhicule inconnu) |
| `HistoriqueInfractions.jsx` | US14 | Daniel Murugarajah | ✅ codé (infractions regroupées et filtrées par zone, réservé aux agents) |
| `AllocationPlaces.jsx` | SCRUM-26 (Jira) | Guillaume Derville | ✅ codé (allocation de places aux employés, réservé aux gestionnaires) |
| `TableauDeBordAnalytique.jsx` | US13 (Jira) | Daniel Murugarajah | ✅ codé (tableau de bord analytique du gestionnaire : occupation, pics d'affluence, infractions, par période et par parking) |
| `AccueilAgent.jsx` | US11 | Daniel Murugarajah | ✅ codé (tableau de bord de l'agent : contrôle rapide, sa journée, véhicules à contrôler, occupation, rafraîchi toutes les 30 s) |
| `Verbalisation.jsx` | US13 | Daniel Murugarajah | ✅ codé (motif selon le contrôle, lieu, récapitulatif puis validation) |
| `VerbalisationResultat.jsx` | US13 | Daniel Murugarajah | ✅ codé (transmission au service distant : avis, attente, refus, nouvel essai) |
| `SuiviOccupation.jsx` | US12 | Léo Wimart | ✅ codé (évolution du taux d'occupation par parking et par période, réservé aux gestionnaires) |
| `ChoisirPlace.jsx` | US1 / US3 / US6 | Mélissa Tefit (plan et sélection) / Daniel Murugarajah (US6), concept d'Achveiya Appudurai | ✅ plan codé, dimensions de la place et adaptation au véhicule (itinéraire vers la place : à faire) |

**Règle simple pour éviter les conflits Git :** chacun travaille sur sa propre branche (`feat/usX-nom-de-la-tache`, comme prévu dans le README du dépôt) et ne modifie que son propre fichier tant que ce n'est pas mergé. Si deux fichiers doivent se parler (ex. `Paiement.jsx` a besoin de `stationnementId`), on en discute au Daily plutôt que de modifier le fichier d'un(e) autre directement.
