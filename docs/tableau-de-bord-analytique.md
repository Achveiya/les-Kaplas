# Tableau de bord analytique du gestionnaire (Jira « US13 »)

Responsable : Daniel Murugarajah.

Attention : dans le code et la doc, « US13 » désigne la verbalisation (`verbalisation-us13.md`). Dans le Jira, l'US13
est le tableau de bord analytique, décrit ici.

> En tant que gestionnaire, je souhaite consulter un tableau de bord analytique, afin de mieux comprendre la demande
> de stationnement.

## Règles métier et critère d'acceptation

| Règle / critère | Où |
|---|---|
| Le tableau de bord agrège au minimum le taux d'occupation moyen, les pics d'affluence et le taux d'infractions | `indicateurs` de l'API, 4 tuiles en haut de l'écran |
| Les données sont consultables par période | Paramètres `du` et `au` ; boutons 7 / 30 / 90 jours et dates au choix |
| Quand le gestionnaire ouvre le tableau de bord, les indicateurs clés s'affichent sous forme de graphiques | 6 graphiques (voir « Écran ») |

## Calcul des indicateurs

Tout est calculé à la lecture (`StatistiquesService`), à partir des stationnements et des infractions déjà
enregistrés : il n'y a ni table ni traitement planifié de statistiques à tenir à jour.

- **Taux d'occupation moyen** : la période est découpée en heures. Chaque stationnement ajoute à chaque heure le temps
  pendant lequel il occupe sa place. Taux = temps occupé / (places en service x temps analysé). 50 % sur une heure
  veut dire qu'en moyenne la moitié des places en service étaient occupées pendant cette heure. La moyenne compte
  toutes les heures, de jour comme de nuit.
- **Pics d'affluence** :
  - `pic` : l'heure la plus chargée de la période (date, heure, taux, nombre moyen de places occupées) ;
  - `heureDePointe` : l'heure de la journée (0 à 23) la plus chargée en moyenne sur la période ;
  - `profilHoraire` (24 heures) et `profilHebdomadaire` (lundi à dimanche) : l'occupation moyenne de chaque heure
    et de chaque jour de la semaine.
- **Taux d'infractions** : infractions relevées pendant la période (hors annulées) pour 100 stationnements commencés
  pendant la période. Avec le nombre de stationnements et leur durée moyenne, pour lire la demande.

Choix de calcul :

- **Fin d'occupation** : la sortie réelle (`fin_reelle`) quand elle est connue, sinon la fin prévue payée.
  L'application ne note pas encore l'heure de sortie (pas de capteur).
- **Places hors service** : exclues de la capacité, et leurs stationnements exclus de l'occupation. Ces
  stationnements comptent quand même dans la demande (nombre de stationnements).
- **Période** : jours `du` et `au` inclus. L'analyse s'arrête à l'heure actuelle : une période qui finit aujourd'hui
  n'est pas diluée par les heures à venir. La journée en cours est donc partielle, et l'écran l'indique.
- Un taux est `null` quand il ne se calcule pas : aucune place dans le périmètre, ou aucun stationnement pour le taux
  d'infractions.

## API (rôle GESTIONNAIRE, jeton `Authorization: Bearer`)

`GET /api/statistiques/tableau-de-bord?du=AAAA-MM-JJ&au=AAAA-MM-JJ&parkingId=`

| Paramètre | Par défaut |
|---|---|
| `au` | aujourd'hui |
| `du` | 7 jours qui finissent à `au` (6 jours avant) |
| `parkingId` | tous les parkings |

Réponse (taux en %, à 0,1 près) :

```json
{
  "periode": { "du": "2026-10-17", "au": "2026-10-23", "jours": 7,
               "debut": "2026-10-17T00:00:00", "fin": "2026-10-23T10:44:00" },
  "parking": null,
  "indicateurs": {
    "places": 76, "tauxOccupationMoyen": 18.2,
    "pic": { "debut": "2026-10-19T11:00:00", "fin": "2026-10-19T12:00:00", "tauxOccupation": 80.8, "placesOccupees": 61.4 },
    "heureDePointe": 11, "tauxOccupationHeureDePointe": 52.2,
    "stationnements": 566, "dureeMoyenneMinutes": 226, "infractions": 16, "tauxInfractions": 2.8
  },
  "parJour": [{ "date": "2026-10-17", "tauxOccupation": 6.4, "stationnements": 50, "infractions": 1 }],
  "profilHoraire": [{ "heure": 0, "tauxOccupation": 1.9 }],
  "profilHebdomadaire": [{ "jour": 1, "libelle": "lundi", "tauxOccupation": 29.4 }],
  "parZone": [{ "zoneId": 2, "code": "B", "nom": "Niveau -1 - Zone B", "parkingId": 1,
                "parking": "Parking Gare Centrale", "places": 15, "tauxOccupation": 28.2, "infractions": 4 }],
  "parMotif": [{ "motif": "AUCUN_STATIONNEMENT", "nombre": 7 }],
  "genereLe": "2026-10-23T10:44:00"
}
```

`parZone` va de la zone la plus occupée à la moins occupée ; `parMotif` du motif le plus fréquent au moins fréquent.

Erreurs `{ code, message }` : `PERIODE_INVALIDE` (400 : date mal écrite, `du` après `au`, période qui commence dans
le futur ou de plus de 366 jours), `PARKING_INCONNU` (404) ; 401 sans session, 403 pour un agent ou un conducteur.

## Écran (`/statistiques`)

`TableauDeBordAnalytique.jsx`, onglet « Statistiques » de `NavigationAgent`, visible seulement pour les gestionnaires.

- Filtres : 7, 30 ou 90 derniers jours, ou dates au choix, et parking. Ils sont gardés dans l'adresse
  (`/statistiques?du=2026-10-01&au=2026-10-23&parkingId=1`) : un lien partagé rouvre la même analyse.
- Indicateurs : taux d'occupation moyen, pic d'affluence, heure de pointe (et jour le plus chargé), taux
  d'infractions (avec le nombre d'infractions, de stationnements et la durée moyenne).
- Graphiques : occupation par jour (courbe, la journée en cours en pointillés), affluence selon l'heure (heure de
  pointe en couleur pleine), infractions par jour, affluence selon le jour de la semaine, occupation par zone,
  infractions par motif.
- Chaque graphique se lit au survol ou au clavier (Tab, et flèches sur la courbe), et a un tableau « Voir les
  données ». Graphiques en SVG faits à la main (`components/Graphiques.jsx`) : aucune dépendance à installer.

## Données de démonstration (profil `seed`)

`DonneesDeTestStatistiques` génère 4 semaines d'historique, avec un rythme propre à chaque parking pour que les pics
se voient : Gare Centrale (pendulaires, arrivées de 6 h à 9 h en semaine), Hôtel de Ville (démarches, heures
d'ouverture), Cité Descartes (campus, en semaine). Environ 2 600 stationnements terminés et 56 infractions (toutes
avant aujourd'hui). Tirage à graine fixe : les mêmes données à chaque démarrage, à la date près.

Ces stationnements finissent au moins 90 minutes avant le démarrage : l'état actuel des places, les véhicules à
contrôler et l'accueil de l'agent ne changent pas. Leurs plaques commencent par W (`WA-100-AA`...). La journée en
cours est donc presque vide dans la démo.

Pour montrer l'écran : se connecter avec `nathalie.roux@example.com` (mot de passe `demo-kaplas`), onglet
« Statistiques », puis « 30 jours » et un parking.

## Tests

`./mvnw test` (`StatistiquesControllerTest`, 20 tests) : indicateurs d'une journée calculés à la main (occupation,
pic, heure de pointe, durée moyenne, taux d'infractions), séries des graphiques, détail par zone et par motif, tous
les parkings ou un seul, parking sans activité ou sans place, données hors période ignorées, période de plusieurs
jours, période par défaut, stationnement en cours compté jusqu'à maintenant, périodes et parking invalides, accès
refusé sans session, à un agent et à un conducteur, la consultation ne modifie rien.

## Limites connues

- Pas de sortie réelle des véhicules : la fin payée sert de fin d'occupation, ce qui sous-estime l'occupation des
  véhicules restés après leur fin payée (sauf quand une infraction est relevée).
- Les réservations et les allocations aux employés ne comptent pas dans l'occupation (seuls les stationnements).
- Capacité = places en service aujourd'hui : une place passée hors service récemment sort aussi des périodes passées.
- Calcul fait à chaque appel : très bien pour quelques milliers de stationnements par mois ; au-delà, il faudrait des
  agrégats par heure pré-calculés.
- Pas d'export (CSV / PDF) ni de comparaison avec la période précédente.
