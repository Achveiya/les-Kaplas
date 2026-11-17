# language: fr
Fonctionnalité: Payer une amende en ligne
  En tant que conducteur, je souhaite être prévenu de mon infraction et la payer dans l'application,
  afin de régler mon amende sans me déplacer.

  Contexte:
    Étant donné un parking avec une place libre au tarif de 2,40 € de l'heure
    Et un conducteur connecté
    Et une amende de 35 € sur son véhicule

  Scénario: Le conducteur paie son amende
    Quand il paie son amende avec la carte "4242 4242 4242 4242"
    Alors l'amende est payée

  Scénario: Une amende payée ne se paie pas deux fois
    Étant donné qu'il a payé son amende
    Quand il paie son amende avec la carte "4242 4242 4242 4242"
    Alors le paiement est refusé avec le code "AMENDE_DEJA_PAYEE"
