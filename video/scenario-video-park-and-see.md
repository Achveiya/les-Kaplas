# Scénario de la vidéo de démo — Park & See

Pour la soutenance du 17/11. Durée visée : environ 6 min. Capture 1920×1080, légendes incrustées en bas, cartons
titres entre les parties, pas de voix.

La vidéo est **fabriquée automatiquement** à partir de ce scénario (voir [README.md](README.md)) : chaque partie est
un script Playwright dans `parties/`, les légendes sont chronométrées pendant le tournage et écrites dans
`legendes.srt`, puis incrustées par ffmpeg. Les textes ci-dessous sont ceux des scripts.

## Règles de mise en forme

- Une seule légende à la fois, au moins 3 s d'affichage.
- Carton titre : fond blanc, titre noir, une phrase de principe en gris.
- Curseur visible, clics mis en évidence (cercle bleu).
- Aucun mot de passe tapé à l'écran : les sessions sont ouvertes hors champ (seul un **mauvais** mot de passe est
  tapé, au plan 5.8, et il est masqué par le champ).
- Le backend est relancé par le script juste avant le tournage (base de démo neuve) ; la partie agent est filmée en
  premier pour que GH-221-KL soit bien en « Dépassement léger ».
- Tout ce qui est montré est réel : écrans de l'application, réponses de l'API, base H2 de la démo, journal du
  serveur, sortie de `./mvnw test`. Seule la photo du véhicule est un dessin de démonstration (et le dit).

## 0. Ouverture

| Plan | À l'écran | Légende |
|---|---|---|
| 0.1 | Carton « Park & See » · Équipe 5 · Les Kaplas | — |
| 0.2 | Écran de connexion | « Trois rôles : conducteur, agent de contrôle, gestionnaire. » |

## 1. Conducteur

Carton : « Le conducteur » · « Trouver une place adaptée, la payer d'avance, arriver sans repayer. »

| Plan | À l'écran | Légende |
|---|---|---|
| 1.1 | Carte | « Camille cherche une place près de la gare. » |
| 1.2 | « Votre véhicule » → Très haut (≥ 2 m) | « Elle indique le gabarit de son véhicule, comme sur les applis du marché. » |
| 1.3 | Plan de Gare Centrale, place A07 : trop basse | « Le serveur compare chaque place au véhicule : ici, la hauteur est limitée à 2,10 m. » |
| 1.4 | Retour sur Moyen, A07 adaptée | « Avec une voiture moyenne, la même place convient. » |
| 1.5 | A04 → « Plus tard » → « Réserver » → dans 1 h | « Une seule action : réserver, maintenant ou plus tard. » |
| 1.6 | Récapitulatif, « Annulation gratuite jusqu'à … » en vert | « Retour des enseignants : une réservation gratuite bloque une place pour rien. » |
| 1.7 | « Payer et réserver · 2,40 € » | « On paie donc le créneau en réservant, remboursé si on annule 30 min avant. » |
| 1.8 | Réservation confirmée, « À venir » | « Réservation confirmée : elle est « à venir », le créneau est payé. » |
| 1.9 | « Annuler » : la fenêtre annonce le remboursement, puis « Oui, annuler » | « Avant d'annuler, le client sait s'il sera remboursé. » puis « Annulée plus de 30 min avant l'arrivée : remboursée en entier. » |
| 1.10 | Nouvelle réservation « Maintenant » : avertissement orange | « Arrivée dans moins de 30 min : l'appli prévient qu'il n'y aura pas de remboursement. » puis « Sans présentation dans les 15 min, la place est libérée et rien n'est remboursé. » |
| 1.11 | « Payer et réserver », puis « Je suis arrivé » | « À l'arrivée, le stationnement démarre sans repayer, jusqu'à la fin du créneau. » |
| 1.12 | Stationnement de démo qui se termine : alerte et « Prolonger » | « 10 min avant la fin, une alerte propose de prolonger en deux clics. » |
| 1.13 | Accueil « Mon compte » | « Tout est au même endroit : stationnement, réservations, paiements, amendes. » |
| 1.14 | « 1 amende à payer » → Mes amendes | « L'amende relevée par l'agent est arrivée dans son compte, avec le montant et le motif. » |
| 1.15 | « Payer 35,00 € » → « Payée le … » | « Elle la paie en ligne : l'amende passe à « payée » et ne peut plus être payée deux fois. » |
| 1.16 | Mes paiements : total dépensé | « Son historique fait le total de ce qu'elle a dépensé, remboursements déduits. » |

*Changement par rapport au premier jet : l'annulation est vraiment faite (on voit le remboursement), puis une
seconde réservation « maintenant » montre l'autre cas de la règle et l'arrivée sans repayer.*

## 2. Calendrier pro, e-mails et paiements réels

| Plan | À l'écran | Légende |
|---|---|---|
| 2.1 | Mon compte → Calendrier professionnel → Apple Calendrier → « Connecter » | « Les réservations s'ajoutent à l'agenda pro, sans double saisie. » |
| 2.2 | Le flux réellement lu par l'agenda : les événements et l'extrait iCalendar (UID, STATUS) | « Vu dans l'agenda : la réservation, avec le lieu et un rappel 15 min avant. » |
| 2.3 | Même écran : la réservation annulée en STATUS:CANCELLED | « Si elle est annulée, le même événement est mis à jour (même UID) : pas de doublon. » |

| 2.4 | Boîte Mailpit : confirmations de réservation et avis d'amende | « Les e-mails partent vraiment : confirmation de réservation, avis d'amende (boîte de test Mailpit). » |
| 2.5 | L'avis d'amende ouvert | « L'avis d'amende : référence, motif, lieu, montant, et comment payer en ligne. » |
| 2.6 | Paiements et remboursements de la démo, lus dans Stripe | « Paiements et remboursements réels chez Stripe, en mode test : c'est le vrai circuit de paiement. » |

*Thunderbird ou GNOME Agenda ne se filment pas avec le script : on montre le flux qu'ils lisent. Les plans 2.4 à 2.6
n'apparaissent que si Mailpit tourne et que la clé Stripe de test est dans `backend/.env.local`.*

## 3. Agent de contrôle

Carton : « L'agent de contrôle » · « Contrôler une plaque, verbaliser seulement quand c'est justifié. »

| Plan | À l'écran | Légende |
|---|---|---|
| 3.1 | Accueil agent | « Sami voit d'abord les véhicules à contrôler, triés par retard. » |
| 3.2 | GH-789-JK : En règle | « En règle : le temps restant, rien d'autre à faire. » |
| 3.3 | GH-221-KL : Dépassement léger | « Tolérance de 10 min : un petit retard n'est pas traité comme une fraude. » |
| 3.4 | EF-456-GH : En infraction | « Au-delà, l'infraction est constatée : le dépassement est le chiffre principal. » |
| 3.5 | « Verbaliser » : motif pré-rempli, photo jointe | « L'agent joint une photo du véhicule comme preuve. » |
| 3.6 | Infraction transmise, avec la photo (EF-456-GH appartient à Camille : elle reçoit l'avis par e-mail) | « Le procès-verbal est transmis au service de verbalisation (5 relances si l'envoi échoue). » puis « La photo est jointe au procès-verbal. » |
| 3.7 | Nouvelle verbalisation de EF-456-GH : motif bloqué | « Pas deux procès-verbaux pour le même dépassement : le motif est bloqué. » |
| 3.8 | Historique, « Voir la photo » | « Dans l'historique, l'heure est fixée par le serveur : le téléphone ne peut pas tricher. » |

## 4. Gestionnaire

Carton : « Le gestionnaire » · « Piloter les parkings avec des données, pas au jugé. »

| Plan | À l'écran | Légende |
|---|---|---|
| 4.1 | Connexion de Nathalie : arrivée sur Occupation | « Nathalie arrive directement sur le suivi de l'occupation. » |
| 4.2 | Graphique 7 jours | « Un relevé tous les quarts d'heure, gardé pour anticiper la demande. » |
| 4.3 | Filtre sur Gare Centrale | « Filtre par parking et par période. » |
| 4.4 | Allocations → zone A → règles d'accès : plage horaire | « Règles par zone : type de véhicule, plage horaire (ici HH:00–HH:00), liste blanche. » |
| 4.5 | Côté conducteur, réservation hors plage → refus | « La règle s'applique tout de suite, sur l'heure du créneau réservé : rien n'est payé. » |
| 4.6 | Allocation d'une place à un employé | « Une place attribuée à un employé disparaît de l'offre publique. » |

*La plage horaire est calculée au moment du tournage (de +3 h à +6 h) pour que la réservation « dans 1 h » soit
toujours en dehors, quelle que soit l'heure de fabrication.*

## 5. Sous le capot

Carton : « Sous le capot » · « Ce qui ne se voit pas à l'écran, mais qu'on peut prouver. »

| Plan | À l'écran | Légende |
|---|---|---|
| 5.1 | Schéma animé des 3 blocs (navigateur → API → base) | « Trois blocs : l'écran affiche, le serveur décide, la base garde la trace. » |
| 5.2 | Même schéma, refus 403 | « Chaque route de l'API vérifie le rôle avant de lire la moindre donnée. » |
| 5.3 | Console H2 : `SHOW TABLES;` | « La base de données : une table par notion du métier. » |
| 5.4 | `SELECT reference, statut, debut, fin, montant_paye, montant_rembourse, cree_le FROM reservation` | « Chaque action laisse une trace datée par le serveur : ici, les réservations de Camille. » |
| 5.5 | `SELECT email, role, mot_de_passe_hash FROM utilisateur` | « Mots de passe hachés avec BCrypt ($2a$10$…), un sel différent par compte. » |
| 5.6 | `SELECT jeton_hash, cree_le, expire_le FROM session_utilisateur` | « La base garde l'empreinte du jeton de session, pas le jeton : une fuite n'ouvre aucun compte. » |
| 5.7 | `SELECT … FROM paiement` | « Paiements : montant, moyen, statut, référence. Aucune colonne pour le numéro de carte. » |
| 5.8 | Requêtes réelles : conducteur → 403, sans compte → 401 | « Cacher un bouton ne suffit pas : le serveur refuse (403 mauvais rôle, 401 sans session). » |
| 5.9 | Connexion : mauvais mot de passe puis e-mail inconnu | « Même réponse dans les deux cas : on ne révèle pas quels comptes existent. » |
| 5.10 | Journal réel du serveur pendant la démo (`numeroCarte=masqué`) et recherche de « 4242 » : 0 résultat | « Le numéro de carte n'est jamais écrit : ni en base, ni dans les logs, ni dans les erreurs. » |
| 5.11 | Carton « Paiement simulé » | « Aucun débit réel. En production, on passerait par un prestataire certifié PCI-DSS. » |
| 5.12 | « Mon profil » | « RGPD : l'utilisateur voit et corrige ses données (nom, e-mail). » |
| 5.13 | Carton En place / Limites | « On préfère montrer nos limites que les cacher. » |
| 5.14 | Sortie réelle de `./mvnw test` | « N tests automatisés, tous verts. » |

*Corrections faites après vérification dans le code : noms réels des colonnes (`mot_de_passe_hash`,
`session_utilisateur.jeton_hash`) ; « Mon profil » ne montre pas le véhicule ; la ligne de journal du paiement a été
ajoutée (`PaiementService`, `ReservationService`) pour que le plan 5.10 soit vrai ; l'onglet Réseau des outils du
navigateur ne se filme pas, les requêtes sont donc envoyées et affichées par une page de l'application.*

## 6. Fin

| Plan | À l'écran |
|---|---|
| 6.1 | « Ce qu'on a changé grâce à vos retours » : paiement d'avance, règle d'annulation, photo sur les amendes, gabarit du véhicule |
| 6.2 | « Park & See · Les Kaplas · Chaire Agile Testing 2026 · ESIEE Paris × Capgemini » |
