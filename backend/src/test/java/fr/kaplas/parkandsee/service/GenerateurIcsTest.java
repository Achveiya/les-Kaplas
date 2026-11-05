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
}
