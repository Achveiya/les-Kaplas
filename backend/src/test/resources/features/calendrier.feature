# language: fr
Fonctionnalité: Synchroniser avec le calendrier pro (SCRUM-34)
  En tant que gestionnaire ou employé,
  je souhaite synchroniser mes réservations de place avec mon calendrier professionnel,
  afin d'organiser mes déplacements sans double saisie.

  Scénario: Synchronisation réussie
    Étant donné un parking avec une place libre au tarif de 2,40 € de l'heure
    Et un conducteur connecté
    Et qu'un utilisateur a connecté son calendrier professionnel
    Quand il réserve une place
    Alors un événement correspondant est créé dans son calendrier
