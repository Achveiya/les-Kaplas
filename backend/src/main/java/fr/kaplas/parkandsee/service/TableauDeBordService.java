package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MotifInfraction;
import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.StatutTransmission;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.AllocationPlaceRepository;
import fr.kaplas.parkandsee.repository.CompteurPlaces;
import fr.kaplas.parkandsee.repository.CompteurStatutPlaces;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ResumeInfractions;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAgentDto;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAgentDto.InfractionAReprendre;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAgentDto.Journee;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAgentDto.OccupationParking;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAgentDto.OccupationZone;
import fr.kaplas.parkandsee.web.dto.TableauDeBordAgentDto.VehiculeAControler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tableau de bord de l'agent (US11) : ce qu'il voit en arrivant. Tout se lit en une poignée de requêtes groupées,
 * quel que soit le nombre de parkings ou de places, pour pouvoir être rafraîchi souvent.
 */
@Service
@Transactional(readOnly = true)
public class TableauDeBordService {

    /** Envois au service distant que l'agent doit reprendre (voir VerbalisationResultat côté écran). */
    static final Set<StatutTransmission> A_REPRENDRE =
            Set.of(StatutTransmission.EN_ATTENTE, StatutTransmission.ECHEC, StatutTransmission.REJETEE);

    private final InfractionRepository infractionRepository;
    private final StationnementRepository stationnementRepository;
    private final PlaceRepository placeRepository;
    private final ZoneRepository zoneRepository;
    private final AllocationPlaceRepository allocationRepository;

    public TableauDeBordService(InfractionRepository infractionRepository,
                                StationnementRepository stationnementRepository, PlaceRepository placeRepository,
                                ZoneRepository zoneRepository,
                                AllocationPlaceRepository allocationRepository) {
        this.infractionRepository = infractionRepository;
        this.stationnementRepository = stationnementRepository;
        this.placeRepository = placeRepository;
        this.zoneRepository = zoneRepository;
        this.allocationRepository = allocationRepository;
    }

    public TableauDeBordAgentDto pour(Long agentId) {
        LocalDateTime maintenant = LocalDateTime.now();
        List<VehiculeAControler> aControler = vehiculesAControler(maintenant);
        return new TableauDeBordAgentDto(maintenant.truncatedTo(ChronoUnit.SECONDS), journee(agentId, maintenant),
                aControler.size(),
                aControler.subList(0, Math.min(aControler.size(), TableauDeBordAgentDto.A_CONTROLER_MAX)),
                occupation(aControler));
    }

    private Journee journee(Long agentId, LocalDateTime maintenant) {
        LocalDateTime minuit = LocalDate.from(maintenant).atStartOfDay();
        ResumeInfractions resume = infractionRepository.resumer(agentId, minuit, StatutInfraction.ANNULEE);
        long equipe = infractionRepository.countByDateInfractionGreaterThanEqualAndStatutNot(minuit,
                StatutInfraction.ANNULEE);
        long aReprendre = infractionRepository.countByAgentIdAndStatutTransmissionIn(agentId, A_REPRENDRE);
        List<InfractionAReprendre> liste = infractionRepository
                .findTop5ByAgentIdAndStatutTransmissionInOrderByDateInfractionDesc(agentId, A_REPRENDRE).stream()
                .map(TableauDeBordService::aReprendre)
                .toList();
        BigDecimal montant = resume.getMontant() == null ? BigDecimal.ZERO : resume.getMontant();
        return new Journee(resume.getNombre(), montant.setScale(2), equipe, aReprendre, liste);
    }

    /** Un seul véhicule par plaque (son dépassement le plus ancien). */
    private List<VehiculeAControler> vehiculesAControler(LocalDateTime maintenant) {
        Set<String> plaques = new LinkedHashSet<>();
        List<VehiculeAControler> resultat = new ArrayList<>();
        for (Stationnement s : stationnementRepository.expiresAControler(maintenant, StatutStationnement.EN_COURS,
                MotifInfraction.STATIONNEMENT_EXPIRE, StatutInfraction.ANNULEE)) {
            if (!plaques.add(s.getVehicule().getImmatriculation())) continue;
            Zone zone = s.getPlace().getZone();
            resultat.add(new VehiculeAControler(s.getId(), s.getVehicule().getImmatriculation(),
                    s.getVehicule().getType(), zone.getParking().getId(), zone.getParking().getNom(), zone.getId(),
                    zone.getCode(), zone.getNiveau(), s.getPlace().getNumero(),
                    s.getFinPrevue().truncatedTo(ChronoUnit.SECONDS),
                    Duration.between(s.getFinPrevue(), maintenant).toMinutes()));
        }
        return resultat;
    }

    private List<OccupationParking> occupation(List<VehiculeAControler> aControler) {
        Map<Long, Map<StatutPlace, Long>> parZone = new HashMap<>();
        for (CompteurStatutPlaces compteur : placeRepository.compterParZoneEtStatut()) {
            parZone.computeIfAbsent(compteur.getZoneId(), cle -> new EnumMap<>(StatutPlace.class))
                    .put(compteur.getStatut(), compteur.getTotal());
        }
        // SCRUM-65 - Une place libre mais allouée à un employé compte parmi les places réservées.
        for (CompteurPlaces allouees : allocationRepository.libresAlloueesParZone(LocalDateTime.now(), StatutPlace.LIBRE, null)) {
            Map<StatutPlace, Long> statuts = parZone.computeIfAbsent(allouees.getCle(), cle -> new EnumMap<>(StatutPlace.class));
            statuts.merge(StatutPlace.LIBRE, -allouees.getLibres(), Long::sum);
            statuts.merge(StatutPlace.RESERVEE, allouees.getLibres(), Long::sum);
        }
        Map<Long, Long> aControlerParZone = new HashMap<>();
        aControler.forEach(v -> aControlerParZone.merge(v.zoneId(), 1L, Long::sum));

        // Zones triées par parking, niveau et code ; les parkings gardent cet ordre.
        Map<Long, List<OccupationZone>> parParking = new LinkedHashMap<>();
        Map<Long, Parking> parkings = new HashMap<>();
        for (Zone zone : zoneRepository.trouverAvecParking(null)) {
            Map<StatutPlace, Long> statuts = parZone.getOrDefault(zone.getId(), Map.of());
            long libres = statuts.getOrDefault(StatutPlace.LIBRE, 0L);
            long occupees = statuts.getOrDefault(StatutPlace.OCCUPEE, 0L);
            long reservees = statuts.getOrDefault(StatutPlace.RESERVEE, 0L);
            long horsService = statuts.getOrDefault(StatutPlace.HORS_SERVICE, 0L);
            parkings.put(zone.getParking().getId(), zone.getParking());
            parParking.computeIfAbsent(zone.getParking().getId(), cle -> new ArrayList<>()).add(new OccupationZone(
                    zone.getId(), zone.getCode(), zone.getNom(), zone.getNiveau(),
                    libres + occupees + reservees + horsService, libres, occupees, reservees, horsService,
                    aControlerParZone.getOrDefault(zone.getId(), 0L)));
        }

        List<OccupationParking> resultat = new ArrayList<>();
        parParking.forEach((parkingId, zones) -> resultat.add(new OccupationParking(parkingId,
                parkings.get(parkingId).getNom(),
                zones.stream().mapToLong(OccupationZone::places).sum(),
                zones.stream().mapToLong(OccupationZone::libres).sum(),
                zones.stream().mapToLong(OccupationZone::occupees).sum(),
                zones.stream().mapToLong(OccupationZone::reservees).sum(),
                zones.stream().mapToLong(OccupationZone::horsService).sum(),
                zones.stream().mapToLong(OccupationZone::aControler).sum(),
                zones)));
        return resultat;
    }

    private static InfractionAReprendre aReprendre(Infraction infraction) {
        return new InfractionAReprendre(infraction.getId(), infraction.getImmatriculation(), infraction.getMotif(),
                infraction.getStatutTransmission(), infraction.getDateInfraction().truncatedTo(ChronoUnit.SECONDS));
    }
}
