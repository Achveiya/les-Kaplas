package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.StatutReservation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * SCRUM-78 - Écrit les réservations et les allocations au format iCalendar (RFC 5545), lu par Google Agenda,
 * Outlook, Apple Calendrier, Thunderbird...
 *
 * Chaque réservation garde le même identifiant d'événement (UID) d'une lecture à l'autre : quand elle change
 * (annulée, expirée), le calendrier met à jour l'événement existant au lieu d'en créer un second. SEQUENCE augmente
 * à chaque changement, et l'événement passe au statut CANCELLED.
 *
 * Les heures sont stockées en heure locale du serveur ({@code parkandsee.calendrier.fuseau}, Europe/Paris par
 * défaut) et écrites en UTC : tous les calendriers les affichent alors à la bonne heure, sans définition de fuseau.
 */
@Component
public class GenerateurIcs {

    private static final DateTimeFormatter FORMAT_UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final DateTimeFormatter FORMAT_HEURE = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE);
    private static final String DOMAINE_UID = "@parkandsee.kaplas.fr";
    private static final int OCTETS_PAR_LIGNE = 75;
    private static final String FIN_DE_LIGNE = "\r\n";

    private final ZoneId fuseau;

    public GenerateurIcs(@Value("${parkandsee.calendrier.fuseau:Europe/Paris}") String fuseau) {
        this.fuseau = ZoneId.of(fuseau);
    }

    /** Un calendrier complet : en-tête, puis un événement par réservation et par allocation. */
    public String calendrier(String nom, List<Reservation> reservations, List<AllocationPlace> allocations,
                             LocalDateTime maintenant) {
        StringBuilder ics = new StringBuilder();
        ligne(ics, "BEGIN:VCALENDAR");
        ligne(ics, "VERSION:2.0");
        ligne(ics, "PRODID:-//Les Kaplas//Park & See//FR");
        ligne(ics, "CALSCALE:GREGORIAN");
        ligne(ics, "METHOD:PUBLISH");
        ligne(ics, "X-WR-CALNAME:" + texte(nom));
        ligne(ics, "X-WR-TIMEZONE:" + fuseau.getId());
        // Les calendriers qui le respectent relisent le flux tous les quarts d'heure.
        ligne(ics, "REFRESH-INTERVAL;VALUE=DURATION:PT15M");
        ligne(ics, "X-PUBLISHED-TTL:PT15M");
        reservations.forEach(reservation -> evenement(ics, reservation, maintenant));
        allocations.forEach(allocation -> evenement(ics, allocation, maintenant));
        ligne(ics, "END:VCALENDAR");
        return ics.toString();
    }

    private void evenement(StringBuilder ics, Reservation reservation, LocalDateTime maintenant) {
        StatutReservation statut = reservation.getStatut();
        boolean annulee = statut == StatutReservation.ANNULEE || statut == StatutReservation.EXPIREE;
        Place place = reservation.getPlace();
        Parking parking = place.getZone().getParking();

        String titre = "Place " + place.getNumero() + " réservée · " + parking.getNom();
        if (statut == StatutReservation.ANNULEE) titre = "Annulée · " + titre;
        if (statut == StatutReservation.EXPIREE) titre = "Expirée · " + titre;

        String description = "Réservation " + reservation.getReference() + "\n"
                + "Place " + place.getNumero() + ", zone " + place.getZone().getCode()
                + ", niveau " + place.getZone().getNiveau() + "\n"
                + "Véhicule " + reservation.getVehicule().getImmatriculation() + "\n"
                + "Présentez-vous avant " + reservation.getLimitePresentation().format(FORMAT_HEURE)
                + " : la place est libérée ensuite.\n"
                + "Le stationnement se paie à l'arrivée dans l'application Park & See.";

        LocalDateTime modifieeLe = reservation.getClotureeLe() != null ? reservation.getClotureeLe() : reservation.getCreeLe();
        // Annulée ou expirée : 1 ; utilisée (le conducteur est arrivé) reste un événement confirmé inchangé.
        int sequence = annulee ? 1 : 0;

        debutEvenement(ics, "reservation-" + reservation.getId(), maintenant, modifieeLe, sequence,
                reservation.getDebut(), reservation.getFin(), titre, description, parking, annulee);
        if (!annulee && statut == StatutReservation.CONFIRMEE) {
            rappel(ics, "Votre place " + place.getNumero() + " vous attend à " + parking.getNom());
        }
        ligne(ics, "END:VEVENT");
    }

    private void evenement(StringBuilder ics, AllocationPlace allocation, LocalDateTime maintenant) {
        boolean revoquee = allocation.getRevoqueeLe() != null;
        Place place = allocation.getPlace();
        Parking parking = place.getZone().getParking();

        String titre = "Place " + place.getNumero() + " attribuée · " + parking.getNom();
        if (revoquee) titre = "Retirée · " + titre;
        String description = "Place attribuée par le gestionnaire du parking.\n"
                + "Place " + place.getNumero() + ", zone " + place.getZone().getCode()
                + ", niveau " + place.getZone().getNiveau() + ".";

        LocalDateTime modifieeLe = revoquee ? allocation.getRevoqueeLe() : allocation.getCreeLe();
        debutEvenement(ics, "allocation-" + allocation.getId(), maintenant, modifieeLe, revoquee ? 1 : 0,
                allocation.getDebut(), allocation.getFin(), titre, description, parking, revoquee);
        ligne(ics, "END:VEVENT");
    }

    private void debutEvenement(StringBuilder ics, String uid, LocalDateTime maintenant, LocalDateTime modifieeLe,
                                int sequence, LocalDateTime debut, LocalDateTime fin, String titre, String description,
                                Parking parking, boolean annule) {
        ligne(ics, "BEGIN:VEVENT");
        ligne(ics, "UID:" + uid + DOMAINE_UID);
        ligne(ics, "DTSTAMP:" + utc(maintenant));
        ligne(ics, "LAST-MODIFIED:" + utc(modifieeLe));
        ligne(ics, "SEQUENCE:" + sequence);
        ligne(ics, "DTSTART:" + utc(debut));
        ligne(ics, "DTEND:" + utc(fin));
        ligne(ics, "SUMMARY:" + texte(titre));
        ligne(ics, "LOCATION:" + texte(parking.getNom() + ", " + parking.getAdresse()));
        ligne(ics, "GEO:" + parking.getLatitude() + ";" + parking.getLongitude());
        ligne(ics, "DESCRIPTION:" + texte(description));
        ligne(ics, "STATUS:" + (annule ? "CANCELLED" : "CONFIRMED"));
        ligne(ics, "TRANSP:" + (annule ? "TRANSPARENT" : "OPAQUE"));
    }

    /** Une alerte 15 minutes avant l'arrivée prévue. */
    private static void rappel(StringBuilder ics, String message) {
        ligne(ics, "BEGIN:VALARM");
        ligne(ics, "ACTION:DISPLAY");
        ligne(ics, "TRIGGER:-PT15M");
        ligne(ics, "DESCRIPTION:" + texte(message));
        ligne(ics, "END:VALARM");
    }

    String utc(LocalDateTime date) {
        return date.atZone(fuseau).withZoneSameInstant(ZoneOffset.UTC).format(FORMAT_UTC);
    }

    /** Échappe une valeur de type TEXT : antislash, point-virgule, virgule et retours à la ligne. */
    static String texte(String valeur) {
        return valeur.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r\n", "\\n").replace("\n", "\\n");
    }

    /**
     * Ajoute une ligne, pliée à 75 octets comme l'exige la norme : la suite repart sur une nouvelle ligne qui commence
     * par une espace. Un caractère accentué (plusieurs octets en UTF-8) n'est jamais coupé en deux.
     */
    static void ligne(StringBuilder ics, String contenu) {
        int octets = 0;
        int limite = OCTETS_PAR_LIGNE;
        for (int i = 0; i < contenu.length(); ) {
            int caractere = contenu.codePointAt(i);
            int taille = new String(Character.toChars(caractere)).getBytes(StandardCharsets.UTF_8).length;
            if (octets + taille > limite) {
                ics.append(FIN_DE_LIGNE).append(' ');
                octets = 0;
                limite = OCTETS_PAR_LIGNE - 1; // l'espace de début de ligne compte
            }
            ics.appendCodePoint(caractere);
            octets += taille;
            i += Character.charCount(caractere);
        }
        ics.append(FIN_DE_LIGNE);
    }
}
