package fr.kaplas.parkandsee.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** SCRUM-78 - Règles du format iCalendar (RFC 5545) que les calendriers exigent pour lire le flux. */
class GenerateurIcsTest {

    @Test
    void echappeLesCaracteresSpeciauxDuTexte() {
        assertThat(GenerateurIcs.texte("Parking Gare, niveau -1; accès\\nord\nsortie B"))
                .isEqualTo("Parking Gare\\, niveau -1\\; accès\\\\nord\\nsortie B");
    }

    @Test
    void plieLesLignesA75OctetsSansCouperUnAccent() {
        String longue = "DESCRIPTION:" + "Réservation à l'Hôtel de Ville éèàç ".repeat(10);
        StringBuilder ics = new StringBuilder();

        GenerateurIcs.ligne(ics, longue);

        String resultat = ics.toString();
        assertThat(resultat).endsWith("\r\n");
        for (String ligne : resultat.split("\r\n")) {
            assertThat(ligne.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
        }
        // Une fois dépliée, la ligne est intacte (aucun caractère coupé ni perdu).
        assertThat(resultat.replace("\r\n ", "")).isEqualTo(longue + "\r\n");
    }

    @Test
    void ecritLesHeuresDeParisEnUtc() {
        GenerateurIcs generateur = new GenerateurIcs("Europe/Paris");

        // Heure d'hiver (UTC+1) et heure d'été (UTC+2)
        assertThat(generateur.utc(LocalDateTime.of(2026, 11, 6, 9, 0))).isEqualTo("20261106T080000Z");
        assertThat(generateur.utc(LocalDateTime.of(2026, 7, 1, 9, 0))).isEqualTo("20260701T070000Z");
    }

    @Test
    void unCalendrierSansReservationResteValide() {
        String ics = new GenerateurIcs("Europe/Paris").calendrier("Test", List.of(), List.of(), LocalDateTime.now());

        assertThat(ics).startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n").endsWith("END:VCALENDAR\r\n")
                .contains("X-WR-TIMEZONE:Europe/Paris").doesNotContain("BEGIN:VEVENT");
    }

    @Test
    void uneLigneDeExactement75OctetsNEstPasPliee() {
        StringBuilder ics = new StringBuilder();
        GenerateurIcs.ligne(ics, "X".repeat(75));
        assertThat(ics.toString()).isEqualTo("X".repeat(75) + "\r\n");
        StringBuilder plus = new StringBuilder();
        GenerateurIcs.ligne(plus, "X".repeat(76));
        assertThat(plus.toString()).isEqualTo("X".repeat(75) + "\r\n X\r\n");
    }

    @Test
    void lEnTeteEtLEvenementContiennentTousLesChampsAttendus() {
        fr.kaplas.parkandsee.domain.Parking parking = new fr.kaplas.parkandsee.domain.Parking(
                "Parking Test", "1 rue T", 48.84, 2.55, new java.math.BigDecimal("2.40"));
        fr.kaplas.parkandsee.domain.Zone zone = new fr.kaplas.parkandsee.domain.Zone(parking, "A", "Zone A", 0);
        fr.kaplas.parkandsee.domain.Place place = new fr.kaplas.parkandsee.domain.Place(
                zone, "A01", fr.kaplas.parkandsee.domain.TypePlace.STANDARD, 5.0, 2.5, null);
        fr.kaplas.parkandsee.domain.Vehicule vehicule = new fr.kaplas.parkandsee.domain.Vehicule(
                "AB-123-CD", fr.kaplas.parkandsee.domain.TypeVehicule.VOITURE, null);
        LocalDateTime debut = LocalDateTime.of(2026, 11, 6, 9, 0);
        fr.kaplas.parkandsee.domain.Reservation confirmee = new fr.kaplas.parkandsee.domain.Reservation("RES-T", place, null,
                vehicule, debut, debut.plusHours(1), debut.plusMinutes(15), debut.minusHours(1));
        fr.kaplas.parkandsee.domain.Reservation annulee = new fr.kaplas.parkandsee.domain.Reservation("RES-A", place, null,
                vehicule, debut, debut.plusHours(1), debut.plusMinutes(15), debut.minusHours(1));
        annulee.annuler(debut.minusMinutes(40));
        fr.kaplas.parkandsee.domain.AllocationPlace revoquee = new fr.kaplas.parkandsee.domain.AllocationPlace(
                place, null, null, debut, debut.plusHours(8), debut.minusDays(1));
        revoquee.revoquer(debut.minusHours(2));

        String ics = new GenerateurIcs("Europe/Paris").calendrier("Mes places", List.of(confirmee, annulee), List.of(revoquee), debut)
                .replace("\r\n ", "");

        assertThat(ics).contains("VERSION:2.0", "PRODID:-//Les Kaplas//Park & See//FR", "CALSCALE:GREGORIAN",
                "METHOD:PUBLISH", "X-WR-CALNAME:Mes places", "X-WR-TIMEZONE:Europe/Paris",
                "REFRESH-INTERVAL;VALUE=DURATION:PT15M", "X-PUBLISHED-TTL:PT15M");
        // Réservation confirmée : heures en UTC, lieu, coordonnées, rappel 15 min avant
        assertThat(ics).contains("DTSTAMP:20261106T080000Z", "DTSTART:20261106T080000Z", "DTEND:20261106T090000Z",
                "LAST-MODIFIED:20261106T070000Z", "LOCATION:Parking Test\\, 1 rue T", "GEO:48.84;2.55",
                "TRANSP:OPAQUE", "BEGIN:VALARM", "ACTION:DISPLAY", "TRIGGER:-PT15M", "END:VALARM");
        // Réservation annulée et allocation retirée : même événement, marqué annulé et transparent
        assertThat(ics).contains("SUMMARY:Annulée · Place A01", "SUMMARY:Retirée · Place A01", "TRANSP:TRANSPARENT",
                "LAST-MODIFIED:20261106T072000Z");
        assertThat(ics.split("STATUS:CANCELLED", -1)).hasSize(3);
        assertThat(ics.split("BEGIN:VALARM", -1)).hasSize(2);
    }
}
