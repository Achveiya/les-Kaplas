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

Tout est calculé à la lecture (`StatistiquesService`) : il n'y a ni table ni traitement planifié de statistiques à
tenir à jour.

- **Taux d'occupation moyen** : calculé sur les **relevés de l'historisation** (US12, un relevé par zone tous les
  quarts d'heure, voir [occupation-us12.md](occupation-us12.md)), avec la même règle : places occupées ou réservées,
  rapportées aux places en service. Pour le même parking et la même période, le taux moyen et le pic sont donc
  **les mêmes que sur l'écran « Occupation »** (un test le vérifie).
- **Pics d'affluence** :
  - `pic` : le relevé le plus chargé de la période (date, heure, taux, places prises) ;
  - `heureDePointe` : l'heure de la journée (0 à 23) la plus chargée en moyenne sur la période ;
  - `profilHoraire` (24 heures) et `profilHebdomadaire` (lundi à dimanche) : les relevés regroupés par heure de la
    journée et par jour de la semaine. Une heure ou un jour sans relevé n'a pas de taux (`null`).
- **Taux d'infractions** : infractions relevées pendant la période (hors annulées) pour 100 stationnements commencés
  pendant la période. Avec le nombre de stationnements et leur durée moyenne (sortie réelle, sinon fin payée), pour
  lire la demande.

Choix de calcul :

- **Moyennes** : places prises additionnées sur les relevés, divisées par les places en service additionnées sur les
  mêmes relevés (comme l'US12). Par zone, par jour, par heure : la même règle sur les relevés du groupe.
- **Places hors service** : exclues du calcul. Les stationnements sur une place hors service comptent quand même dans
  la demande (nombre de stationnements).
- **Période** : jours `du` et `au` inclus. L'analyse s'arrête à l'heure actuelle : une période qui finit aujourd'hui
  n'est pas diluée par les heures à venir. La journée en cours est donc partielle, et l'écran l'indique.
- Un taux est `null` quand il ne se calcule pas : aucun relevé (aucune place en service), ou aucun stationnement pour
  le taux d'infractions.

## Différence avec l'écran « Occupation » (US12)

| | Occupation (US12) | Statistiques (US13 du Jira) |
|---|---|---|
| Question | Comment l'occupation évolue-t-elle ? | Comment se comporte la demande ? |
| Contenu | Courbe d'évolution, historique d'une place | Profils par heure et par jour de la semaine, zones, infractions et motifs |
| Occupation | Relevés de l'historisation | Les mêmes relevés, mêmes taux |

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
    "pic": { "debut": "2026-10-19T10:15:00", "fin": "2026-10-19T10:30:00", "tauxOccupation": 80.8, "placesOccupees": 61 },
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

- **Occupation** : les relevés des 30 derniers jours simulés par `DonneesDeTestOccupation` (US12).
- **Demande et infractions** : `DonneesDeTestStatistiques` génère 30 jours de stationnements terminés, avec un rythme
  propre à chaque parking (Gare Centrale : pendulaires ; Hôtel de Ville : heures d'ouverture ; Cité Descartes :
  campus en semaine), et environ 2,5 % d'infractions, toutes avant aujourd'hui. Tirage à graine fixe : les mêmes
  données à chaque démarrage, à la date près.

Ces stationnements finissent au moins 90 minutes avant le démarrage : l'état actuel des places, les véhicules à
contrôler et l'accueil de l'agent ne changent pas. Leurs plaques commencent par W (`WA-100-AA`...).

Pour montrer l'écran : se connecter avec `nathalie.roux@example.com` (mot de passe `demo-kaplas`), onglet
« Statistiques », puis « 30 jours » et un parking.

## Tests

`./mvnw test` (`StatistiquesControllerTest`, 20 tests) : indicateurs d'une journée calculés à la main (occupation,
pic, heure de pointe, durée moyenne, taux d'infractions), séries des graphiques, détail par zone et par motif, tous
les parkings ou un seul, parking sans activité ou sans place, données hors période ignorées, période de plusieurs
jours, période par défaut, même taux moyen et même pic que le suivi de l'occupation (US12), périodes et parking
invalides, accès refusé sans session, à un agent et à un conducteur, la consultation ne modifie rien.

## Limites connues

- La demande compte les stationnements payés : un véhicule garé sans payer n'apparaît que s'il est verbalisé.
- La durée d'un stationnement est sa fin payée quand la sortie réelle est inconnue (pas de capteur).
- Capacité affichée = places en service aujourd'hui ; les taux, eux, utilisent les places en service de chaque relevé.
- Calcul fait à chaque appel : très bien pour quelques mois de relevés ; au-delà, il faudrait des agrégats pré-calculés.
- Pas d'export (CSV / PDF) ni de comparaison avec la période précédente.
