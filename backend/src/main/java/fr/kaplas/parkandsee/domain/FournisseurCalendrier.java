package fr.kaplas.parkandsee.domain;

/**
 * SCRUM-34 - Calendrier professionnel auquel l'utilisateur abonne son flux de réservations. Le fournisseur sert à
 * proposer le bon bouton d'ajout (Google Agenda, Outlook) ; le flux lui-même est le même pour tous (iCalendar).
 */
public enum FournisseurCalendrier {
    GOOGLE,
    OUTLOOK,
    APPLE,
    AUTRE
}
