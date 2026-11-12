# Roadmap de Park & See : phases 1 à 3

Le projet répond à l'appel d'offres d'une agglomération qui veut moderniser son stationnement. Le développement
couvre la **phase 1** ; les phases 2 et 3 décrivent la suite, et le code est déjà préparé pour une partie d'entre
elles.

| Phase | Périmètre | État |
|---|---|---|
| **1** | Parkings publics (ouvrages) | **Livrée** : sprints 1 à 3 |
| **2** | Stationnement sur voirie, zone pilote | Préparée : voir [zone-pilote.md](zone-pilote.md) |
| **3** | Généralisation à l'agglomération et services connectés | Envisagée |

## Phase 1 : parkings publics (livrée)

| Sprint | Livré |
|---|---|
| **1** (25/09 → 09/10) | Carte des places disponibles en temps réel, plan du parking, dimensions et compatibilité des places ; paiement simulé et reçu ; alerte avant expiration et prolongation ; comptes conducteur et agent ; contrôle d'une plaque |
| **2** (09/10 → 23/10) | Tableau de bord de l'agent ; verbalisation et envoi à l'API de verbalisation (relances) ; historique des infractions par zone ; réservation à l'avance et expiration automatique ; allocation de places aux employés |
| **3** (23/10 → 06/11) | Suivi de l'occupation dans le temps (gestionnaire) ; règles d'accès par zone et leur historique ; connexion SSO ; synchronisation avec le calendrier pro ; retours des enseignants : réservation payée d'avance avec règle d'annulation, photo de preuve sur l'amende, gabarit du véhicule |
| **Avant la soutenance** | Paiement des amendes en ligne ; paiements et remboursements par Stripe (mode test) ; vrais e-mails (Mailpit) ; total dépensé ; CI GitHub Actions ; tests d'acceptation Cucumber ; mutation testing ; tests de bout en bout |

**Qualité** : 271 tests backend (dont 9 scénarios d'acceptation), 8 tests frontend, 6 parcours de bout en bout, 84 %
de couverture des lignes, 83 % des mutants tués sur les règles métier. Voir
[tests-acceptation.md](tests-acceptation.md), [mutation-testing.md](mutation-testing.md),
[tests-bout-en-bout.md](tests-bout-en-bout.md).

**Limites connues de la phase 1**, à traiter avant une mise en service :
- paiement en mode test (passage en production : compte Stripe activé, certification PCI-DSS du prestataire) ;
- l'API de verbalisation est simulée (raccordement réel à l'ANTAI à faire) ;
- un véhicule de test unique pour les comptes : le conducteur devra enregistrer ses véhicules ;
- pas de suppression de compte ni de durée de conservation automatique des données (RGPD) ;
- application non déployée (fonctionne en local) ; Google Agenda et Outlook en ligne ont besoin d'une adresse
  publique pour lire le flux du calendrier.

## Phase 2 : stationnement sur voirie

Passer des parkings fermés à la rue, en commençant par **une zone pilote** (détails : [zone-pilote.md](zone-pilote.md)).

- **Places sur voirie** : tronçons de rue découpés en zones, places marquées ou non (capacité par tronçon).
- **Règles locales** : tarif par zone et par horaire, durée maximale, gratuité certains jours, places réservées
  (livraisons, PMR, résidents). Les règles d'accès par zone de la phase 1 sont la base.
- **Paiement de rue** : le conducteur paie par zone (pas de place numérotée) ; l'agent contrôle par plaque, comme en
  phase 1.
- **Forfait post-stationnement (FPS)** : sur voirie, l'amende devient un FPS ; le paiement en ligne des amendes
  existe déjà.
- **Mesure** : taux de rotation, durée moyenne, recettes, contrôles par zone (le suivi de l'occupation existe déjà).

## Phase 3 : généralisation et services connectés

- Extension à toutes les communes de l'agglomération ; paramétrage des règles par commune.
- Capteurs ou caméras de lecture de plaques pour l'occupation réelle (aujourd'hui saisie par les paiements).
- Application mobile installable (PWA), notifications push.
- Abonnements résidents et professionnels, paiement par prélèvement.
- Ouverture des données d'occupation (open data) et interface pour les applications de navigation.
- Raccordements réels : ANTAI pour les amendes, prestataire de paiement certifié, annuaire de l'agglomération (SSO).
