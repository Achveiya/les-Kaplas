# Préparation de la zone pilote et extension des règles locales (phase 2)

Avant de passer à toute la voirie, on teste la phase 2 sur **une zone pilote**, pendant une durée limitée, avec des
critères de réussite fixés à l'avance.

## Choix de la zone

**Proposition : le quartier de la gare de Noisy-le-Grand (Mont d'Est), autour du parking Gare Centrale.**

| Critère | Pourquoi ce quartier |
|---|---|
| Forte demande | Gare RER, bureaux, centre commercial : rotation rapide, beaucoup de conflits de stationnement |
| Mixité des usages | Navetteurs, clients, livraisons, résidents : tous les cas de règles locales se présentent |
| Lien avec la phase 1 | Le parking Gare Centrale est déjà géré : on compare ouvrage et voirie au même endroit |
| Taille maîtrisable | Une dizaine de rues, une à deux équipes d'agents |

## Règles locales de la zone

Ce qui existe déjà dans l'application (règles d'accès par zone, gérées par le gestionnaire, avec leur historique) :

| Règle | En phase 1 |
|---|---|
| Type de véhicule autorisé | ✅ (ex. zone réservée aux motos) |
| Plage horaire d'accès | ✅ (ex. 8 h–20 h, y compris une plage qui passe minuit) |
| Liste blanche (plaques, e-mails) | ✅ (ex. employés, véhicules de service) |
| Historique des modifications | ✅ (qui, quand, quoi, côté serveur) |

**Extensions à développer pour la zone pilote :**

| Règle locale | Exemple dans la zone | Ce qu'il faut ajouter |
|---|---|---|
| Tarif par zone et par horaire | 2,40 € / h en journée, gratuit la nuit et le dimanche | grille de tarifs liée à la zone, appliquée au calcul du montant |
| Durée maximale | 2 h maximum près de la gare | contrôle de la durée au paiement et à la réservation |
| Places de livraison | 7 h–11 h réservées aux livraisons, libres ensuite | type de règle « livraison » avec plage horaire |
| Stationnement résident | tarif réduit pour les résidents enregistrés | justificatif et liste blanche à tarif réduit |
| Places PMR | contrôle de la carte de stationnement | réutiliser le type de place PMR existant |
| Jours particuliers | marché le mardi matin : stationnement interdit | calendrier d'exceptions par zone |

Principe de conception : **une règle = une zone + un critère + une période**. C'est le modèle déjà utilisé par les
règles d'accès ; les extensions s'y ajoutent sans changer le contrôle de l'agent (toujours par plaque).

## Déroulement du pilote

1. **Préparer** (2 semaines) : découper la zone en tronçons, saisir les règles locales, former les agents.
2. **Informer** : panneaux dans la zone, page dans l'application, message aux conducteurs déjà inscrits.
3. **Lancer** (3 mois) : paiement et contrôle dans la zone pilote ; le reste de la ville ne change pas.
4. **Mesurer chaque mois** et ajuster les règles (le gestionnaire les modifie sans nouvelle version de l'application).
5. **Décider** : extension, ajustement ou arrêt, selon les critères ci-dessous.

## Critères de réussite

| Indicateur | Objectif | Source dans l'application |
|---|---|---|
| Taux d'occupation aux heures de pointe | entre 80 et 90 % (assez de places libres pour en trouver une) | suivi de l'occupation (gestionnaire) |
| Part des stationnements payés | + 20 points par rapport à avant le pilote | paiements et contrôles |
| Contestations d'amendes | moins de 5 % | statut des infractions, photo de preuve |
| Satisfaction des conducteurs | au moins 7 / 10 | questionnaire en fin de pilote |
| Incidents techniques bloquants | aucun | journal du serveur, CI |

## Risques et réponses

| Risque | Réponse |
|---|---|
| Report du stationnement dans les rues voisines | mesurer aussi les rues limitrophes ; étendre la zone si besoin |
| Mécontentement des résidents | tarif résident dès le lancement, information en amont |
| Règles trop complexes pour les conducteurs | une règle affichée clairement avant de payer (comme la règle d'annulation) |
| Réseau mobile faible pour les agents | contrôle déjà conçu pour fonctionner avec peu de requêtes ; envoi des PV relancé automatiquement |
