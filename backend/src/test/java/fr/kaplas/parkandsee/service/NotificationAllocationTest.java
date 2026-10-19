package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Zone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SCRUM-26 - Contenu des notifications d'allocation : à qui elles sont adressées et ce qu'elles disent. Test simple,
 * sans serveur : l'envoi est remplacé par une liste qui garde les messages.
 */
class NotificationAllocationTest {

    private record Message(String destinataire, String objet, String texte) {
    }

    private final List<Message> envoyes = new ArrayList<>();

    private final NotificationAllocation notification = new NotificationAllocation() {
        @Override
        protected void envoyer(String destinataire, String objet, String message) {
            envoyes.add(new Message(destinataire, objet, message));
        }
    };

    private AllocationPlace allocation;

    @BeforeEach
    void preparerAllocation() {
        Parking parking = new Parking("Parking Gare Centrale", "1 place de la Gare", 48.84, 2.55, new BigDecimal("2.40"));
        Zone zone = new Zone(parking, "A", "Niveau 0 - Zone A", 0);
        Place place = new Place(zone, "A04", TypePlace.STANDARD, 5.0, 2.5, null);
        Utilisateur employe = new Utilisateur("Durand", "Sami", "sami.durand@example.com", "hash", Role.AGENT);
        Utilisateur gestionnaire = new Utilisateur("Roux", "Nathalie", "nathalie.roux@example.com", "hash",
                Role.GESTIONNAIRE);
        allocation = new AllocationPlace(place, employe, gestionnaire, LocalDateTime.of(2026, 10, 20, 8, 0),
                LocalDateTime.of(2026, 11, 20, 18, 30), LocalDateTime.of(2026, 10, 19, 14, 0));
    }

    @Test
    void lAttributionEstAdresseeALEmployeAvecLaPlaceEtLaPeriode() {
        notification.attribution(allocation);

        assertThat(envoyes).hasSize(1);
        Message message = envoyes.get(0);
        assertThat(message.destinataire()).isEqualTo("sami.durand@example.com");
        assertThat(message.objet()).contains("allouée");
        assertThat(message.texte())
                .contains("Sami")
                .contains("A04")
                .contains("zone A")
                .contains("niveau 0")
                .contains("Parking Gare Centrale")
                .contains("20/10/2026 à 08:00")
                .contains("20/11/2026 à 18:30");
    }

    @Test
    void laRevocationEstAdresseeALEmployeEtDitQueLAllocationEstRetiree() {
        notification.revocation(allocation);

        assertThat(envoyes).hasSize(1);
        Message message = envoyes.get(0);
        assertThat(message.destinataire()).isEqualTo("sami.durand@example.com");
        assertThat(message.objet()).contains("n'est plus allouée");
        assertThat(message.texte())
                .contains("A04")
                .contains("Parking Gare Centrale")
                .contains("retirée");
    }
}
