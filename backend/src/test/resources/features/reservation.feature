# language: fr
Fonctionnalité: Réserver une place à l'avance, payée à la réservation (US5)
  En tant que conducteur, je souhaite réserver une place à l'avance,
  afin d'être sûr de trouver une place à mon arrivée.
  Retour des enseignants : une réservation gratuite bloque une place pour rien.

  Contexte:
    Étant donné un parking avec une place libre au tarif de 2,40 € de l'heure
    Et un conducteur connecté

  Scénario: Le créneau est payé à la réservation
    Quand il réserve la place dans 2 heures pour 60 minutes avec la carte "4242 4242 4242 4242"
    Alors la réservation est confirmée
    Et il a payé 2,40 €
    Et la place n'est plus libre

  Scénario: Une carte refusée ne réserve rien
    Quand il réserve la place dans 2 heures pour 60 minutes avec la carte "4000 0000 0000 0002"
    Alors le paiement est refusé
    Et la place est toujours libre

  Scénario: Une annulation 30 minutes avant l'arrivée ou plus est remboursée
    Étant donné qu'il a réservé la place dans 2 heures pour 60 minutes
    Quand il annule sa réservation
    Alors il est remboursé de 2,40 €
    Et la place est toujours libre

  Scénario: Une annulation tardive n'est pas remboursée
    Étant donné qu'il a réservé la place dans 20 minutes pour 60 minutes
    Quand il annule sa réservation
    Alors il n'est pas remboursé
    Et la place est toujours libre

  Scénario: À l'arrivée, le stationnement démarre sans repayer
    Étant donné qu'il a réservé la place maintenant pour 60 minutes
    Quand il signale son arrivée
    Alors son stationnement démarre jusqu'à la fin du créneau
    Et la place est occupée
