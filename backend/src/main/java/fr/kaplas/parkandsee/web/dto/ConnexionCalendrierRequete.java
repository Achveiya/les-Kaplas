package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.FournisseurCalendrier;

/** SCRUM-77 - Corps de POST /api/calendrier : le calendrier à connecter (GOOGLE, OUTLOOK, APPLE ou AUTRE). */
public record ConnexionCalendrierRequete(FournisseurCalendrier fournisseur) {
}
