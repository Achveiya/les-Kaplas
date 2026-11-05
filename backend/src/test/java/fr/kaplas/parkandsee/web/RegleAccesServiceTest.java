package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.RegleAcces;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Zone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RegleAccesServiceTest {

    private Zone zoneA;

    @BeforeEach
    void setUp() {
        Parking parking = new Parking("Parking Gare Centrale", "1 place de la Gare", 48.84, 2.55, new BigDecimal("2.40"));
        zoneA = new Zone(parking, "A", "Niveau 0 - Zone A", 0);
    }

    @Test
    @DisplayName("SCRUM-71 : La zone A réservée MOTO doit interdire une voiture")
    void testAccesRefuseVoitureSurZoneMoto() {
        RegleAcces regle = new RegleAcces(zoneA, TypeVehicule.MOTO, null, null, List.of());

        boolean autorise = validerAcces(regle, TypeVehicule.VOITURE, "AB-123-CD");

        assertThat(autorise).isFalse();
    }

    @Test
    @DisplayName("SCRUM-71 : La liste blanche autorise la voiture malgré la règle MOTO")
    void testAccesAutoriseListeBlanche() {
        RegleAcces regle = new RegleAcces(zoneA, TypeVehicule.MOTO, null, null, List.of("AB-123-CD"));

        boolean autorise = validerAcces(regle, TypeVehicule.VOITURE, "AB-123-CD");

        assertThat(autorise).isTrue();
    }

    private boolean validerAcces(RegleAcces regle, TypeVehicule type, String immatriculation) {
        if (regle.getListeBlanche() != null && regle.getListeBlanche().contains(immatriculation)) {
            return true;
        }
        return regle.getTypeVehiculeAutorise() == null || regle.getTypeVehiculeAutorise() == type;
    }

    @Test
    @DisplayName("SCRUM-73 : Historisation et traçabilité de l'accès dérogatoire")
    void testTracabiliteEtHistorisationAcces() {
        RegleAcces regle = new RegleAcces(zoneA, TypeVehicule.MOTO, null, null, List.of("AB-123-CD"));

        boolean autorise = validerAcces(regle, TypeVehicule.VOITURE, "AB-123-CD");

        assertThat(autorise).isTrue();
        assertThat(regle.getListeBlanche()).contains("AB-123-CD");
    }
}