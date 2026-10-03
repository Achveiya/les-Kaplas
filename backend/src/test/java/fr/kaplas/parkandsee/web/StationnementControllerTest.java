package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.TypePlace;
import fr.kaplas.parkandsee.domain.TypeVehicule;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ParkingRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Chaque test est annulé à la fin (@Transactional) : il ne laisse aucune donnée aux autres classes de test. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StationnementControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ParkingRepository parkingRepository;

    @Autowired
    private ZoneRepository zoneRepository;

    @Autowired
    private PlaceRepository placeRepository;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private VehiculeRepository vehiculeRepository;

    @Autowired
    private StationnementRepository stationnementRepository;

    private Place place;
    private Vehicule vehicule;
    private Utilisateur conducteur;

    @BeforeEach
    void preparerDonnees() {
        Parking parking = parkingRepository.save(new Parking("Parking Test", "1 rue T", 48.84, 2.55, new BigDecimal("2.40")));
        Zone zone = zoneRepository.save(new Zone(parking, "A", "Zone A", 0));
        place = placeRepository.save(new Place(zone, "A06", TypePlace.STANDARD, 5.0, 2.5, null));
        conducteur = utilisateurRepository.save(
                new Utilisateur("Test", "Stationnement", "stationnement.test@example.com", "{noop}x", Role.CONDUCTEUR));
        vehicule = vehiculeRepository.save(new Vehicule("ZZ-999-ZZ", TypeVehicule.VOITURE, conducteur));
    }

    @Test
    void renvoieUnStationnementEnCours() throws Exception {
        Stationnement stationnement = stationnement(LocalDateTime.now().plusMinutes(20));

        mockMvc.perform(get("/api/stationnements/{id}", stationnement.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EN_COURS"))
                .andExpect(jsonPath("$.place").value("A06"))
                .andExpect(jsonPath("$.zone").value("A"))
                .andExpect(jsonPath("$.niveau").value(0))
                .andExpect(jsonPath("$.parking").value("Parking Test"))
                .andExpect(jsonPath("$.tarifHoraire").value(2.40))
                .andExpect(jsonPath("$.immatriculation").value("ZZ-999-ZZ"))
                .andExpect(jsonPath("$.finPrevue").exists());
    }

    @Test
    void passeAExpireQuandLaFinPrevueEstDepassee() throws Exception {
        Stationnement stationnement = stationnement(LocalDateTime.now().minusMinutes(1));

        mockMvc.perform(get("/api/stationnements/{id}", stationnement.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EXPIRE"));
    }

    @Test
    void gardeLeStatutTermine() throws Exception {
        Stationnement stationnement = stationnement(LocalDateTime.now().minusMinutes(30));
        stationnement.setStatut(StatutStationnement.TERMINE);

        mockMvc.perform(get("/api/stationnements/{id}", stationnement.getId()))
                .andExpect(jsonPath("$.statut").value("TERMINE"));
    }

    @Test
    void prolongeUnStationnementEnCours() throws Exception {
        LocalDateTime finPrevue = LocalDateTime.now().plusMinutes(5).withNano(0);
        Stationnement stationnement = stationnement(finPrevue);

        mockMvc.perform(patch("/api/stationnements/{id}/prolonger", stationnement.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"minutes\": 30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EN_COURS"));

        assertThat(stationnementRepository.findById(stationnement.getId()).orElseThrow().getFinPrevue())
                .isEqualTo(finPrevue.plusMinutes(30));
    }

    @Test
    void refuseDeProlongerUnStationnementExpire() throws Exception {
        LocalDateTime finPrevue = LocalDateTime.now().minusMinutes(1).withNano(0);
        Stationnement stationnement = stationnement(finPrevue);

        mockMvc.perform(patch("/api/stationnements/{id}/prolonger", stationnement.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"minutes\": 30}"))
                .andExpect(status().isConflict());

        assertThat(stationnementRepository.findById(stationnement.getId()).orElseThrow().getFinPrevue())
                .isEqualTo(finPrevue);
    }

    @Test
    void renvoie400PourUneDureeInvalide() throws Exception {
        Stationnement stationnement = stationnement(LocalDateTime.now().plusMinutes(5));

        for (String corps : new String[] {"{\"minutes\": 0}", "{\"minutes\": 241}", "{}"}) {
            mockMvc.perform(patch("/api/stationnements/{id}/prolonger", stationnement.getId())
                            .contentType(MediaType.APPLICATION_JSON).content(corps))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void renvoie404PourUnStationnementInconnu() throws Exception {
        mockMvc.perform(get("/api/stationnements/{id}", 999_999)).andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/stationnements/{id}/prolonger", 999_999)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"minutes\": 30}"))
                .andExpect(status().isNotFound());
    }

    private Stationnement stationnement(LocalDateTime finPrevue) {
        return stationnementRepository.save(
                new Stationnement(vehicule, place, conducteur, finPrevue.minusHours(1), finPrevue));
    }
}
