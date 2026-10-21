# Allocation des places aux employés (Jira SCRUM-26 / « US11 »)

Responsable : Guillaume Derville. Sous-tâches : SCRUM-64 (interface du gestionnaire) et SCRUM-65 (API d'allocation et notification).

Attention : dans le code et la doc, « US11 » désigne l'accueil de l'agent (`accueil-agent-us11.md`). Dans le Jira, l'US11 est l'allocation des places, décrite ici.

## Principe

Un gestionnaire alloue une place à un employé du parking (compte AGENT ou GESTIONNAIRE) pour une période (début et fin). L'employé est prévenu. Le gestionnaire peut révoquer une allocation à venir ou en cours.

Statut d'une allocation, calculé à la date du jour : `A_VENIR`, `EN_COURS`, `TERMINEE`, `REVOQUEE`.

## API (rôle GESTIONNAIRE, jeton `Authorization: Bearer`)

| Méthode | Adresse | Rôle |
|---|---|---|
| POST | `/api/allocations` | Alloue une place : `{ placeId, employeId, debut, fin }` (dates `AAAA-MM-JJTHH:MM`). 201 |
| GET | `/api/allocations?parkingId=` | Liste, de la plus récente à la plus ancienne |
| GET | `/api/allocations/{id}` | Détail |
| DELETE | `/api/allocations/{id}` | Révoque et prévient l'employé |
| GET | `/api/allocations/employes` | Employés à qui allouer |

Erreurs `{ code, message }` : `PLACE_REQUISE`, `EMPLOYE_REQUIS`, `PERIODE_INVALIDE` (fin avant début, fin passée, plus de 366 jours, format) et `COMPTE_NON_EMPLOYE` (400) ; `EMPLOYE_INCONNU`, `PLACE_INCONNUE`, `ALLOCATION_INCONNUE` (404) ; `PLACE_HORS_SERVICE`, `PLACE_OCCUPEE` (allocation qui commence maintenant sur une place occupée ou réservée par un conducteur), `PLACE_DEJA_ALLOUEE` (période qui en chevauche une autre non révoquée), `ALLOCATION_CLOTUREE` (409) ; 401 sans session, 403 pour un autre rôle.

La place est verrouillée pendant la vérification, pour que deux gestionnaires ne puissent pas allouer la même place en même temps.

## Place indisponible pour les autres usagers (SCRUM-65)

Pendant une allocation en cours (non révoquée, commencée et pas finie), la place n'est pas disponible pour les
autres usagers :

- l'API de disponibilité ne la compte pas parmi les places libres (parkings, zones), ne la renvoie pas avec
  `?statut=LIBRE`, et la présente avec le statut `RESERVEE` (plan, fiche de la place, accueil de l'agent) ;
- la réservation (US5) est refusée (409 `PLACE_INDISPONIBLE`) si son créneau chevauche une allocation, et le
  paiement (US2) l'est si la durée payée en chevauche une.

Le statut enregistré de la place ne change pas : c'est l'allocation, avec ses dates, qui fait foi. Une allocation
n'a donc besoin d'aucun traitement planifié pour commencer ou finir, et sa révocation rend la place aussitôt.

## Notification

`NotificationAllocation` prévient l'employé à l'attribution et à la révocation. L'envoi est simulé par un log (`[NOTIFICATION ALLOCATION]`), comme le projet n'a pas encore de serveur d'e-mail. Un échec d'envoi ne bloque jamais l'allocation : `notifieeLe` reste vide et l'écran le signale. Pour envoyer de vrais e-mails, il suffit d'implémenter `envoyer(...)` (JavaMailSender), idéalement avec le `NotificationService` de la PR SCRUM-23 une fois mergée.

## Écran (`/allocations`)

`AllocationPlaces.jsx` : formulaire (parking, zone, place, employé, début, fin), liste filtrable par parking (`?parkingId=`) et par statut, révocation en deux temps. Onglet « Allocations » ajouté à `NavigationAgent`, visible seulement pour les gestionnaires.

## Données de démonstration (profil `seed`)

Gestionnaire `nathalie.roux@example.com`, agent `karim.benali@example.com`, mot de passe `demo-kaplas`. Trois allocations dans le Parking Gare Centrale (A19 en cours, A07 à venir, B04 terminée).

## Limites connues

- Une allocation à venir n'empêche pas un conducteur déjà garé ou ayant réservé de rester : seule une allocation qui commence tout de suite est refusée sur une place occupée ou réservée.
- La prolongation d'un stationnement en cours n'est pas comparée aux allocations.
- Un même employé peut avoir plusieurs places sur une même période.
- Tests : `./mvnw test` (`AllocationControllerTest`, `AllocationNotificationTest`, `NotificationAllocationTest`).
