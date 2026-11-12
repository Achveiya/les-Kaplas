# language: fr
Fonctionnalité: Place attribuée à un employé (SCRUM-65)
  En tant que conducteur, je souhaite qu'une place attribuée à un employé ne soit pas réservable,
  afin de ne jamais réserver une place qui ne sera pas libre.

  Scénario: Une place attribuée à un employé n'est pas réservable
    Étant donné un parking avec une place libre au tarif de 2,40 € de l'heure
    Et un conducteur connecté
    Et la place est attribuée à un employé pour les 4 prochaines heures
    Quand il réserve la place dans 2 heures pour 60 minutes avec la carte "4242 4242 4242 4242"
    Alors la réservation est refusée avec le code "PLACE_INDISPONIBLE"
    Et la place n'apparaît pas parmi les places libres
