# Mutation testing (PIT)

La couverture dit quelles lignes sont exécutées par les tests, pas si les tests **détectent** une erreur. PIT modifie
le code (inverse une condition, déplace une borne, supprime un appel…) et relance les tests : un mutant « tué » fait
échouer au moins un test ; un mutant « survivant » est un bug que nos tests laisseraient passer.

- Lancer : `cd backend && ./mvnw -Pmutation test-compile org.pitest:pitest-maven:mutationCoverage`
  (rapport : `backend/target/pit-reports/index.html`), ou dans GitHub Actions : « Mutation testing » → « Run workflow ».
- Classes ciblées (les règles métier) : `ReservationService`, `RegleAccesService`, `AmendeService`, `GenerateurIcs`,
  `CompatibilitePlace`, `BaremeAmendes`.

## Ce que PIT nous a appris

| | Mutants tués | Force de test |
|---|---|---|
| Premier passage | 145/198 (73 %) | 81 % |
| Après les tests ajoutés | 164/198 (83 %) | 92 % |

Survivants trouvés au premier passage, et le test ajouté pour chacun :

| Mutant survivant | Risque réel | Test ajouté |
|---|---|---|
| Suppression de l'appel au remboursement Stripe à l'annulation | Le client est noté « remboursé » sans l'être | `leRemboursementEstDemandeAuPrestataireSeulementSiLAnnulationEstAssezTot` |
| Bornes de durée 30 min / 24 h déplacées | Créneau de 29 min ou de 24 h 01 accepté | `laDureeVaDe30MinutesA24HeuresBornesComprises` |
| Filtre sur l'identifiant de l'amende supprimé | Payer une amende en paie une autre | `cEstLAmendeDemandeeQuiEstPayee` |
| Bornes des plages horaires inversées | Accès autorisé à 20 h pour une règle 8 h–20 h | `RegleAccesServiceTest` (début inclus, fin exclue, minuit) |
| Lignes du flux iCalendar supprimées | Agenda qui n'affiche plus le lieu, l'heure ou le rappel | `lEnTeteEtLEvenementContiennentTousLesChampsAttendus` |

Les survivants restants concernent surtout du code défensif (verrous de place, ancien paiement à l'arrivée des
réservations non payées d'avance) : ils sont listés dans le rapport.
