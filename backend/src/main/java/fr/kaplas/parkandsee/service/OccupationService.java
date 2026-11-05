package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.ChangementStatutPlace;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.ReleveOccupation;
import fr.kaplas.parkandsee.domain.StatutPlace;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.ChangementStatutPlaceRepository;
import fr.kaplas.parkandsee.repository.CompteurStatutPlaces;
import fr.kaplas.parkandsee.repository.PlaceRepository;
import fr.kaplas.parkandsee.repository.ReleveOccupationRepository;
import fr.kaplas.parkandsee.repository.ZoneRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * US12 - Suivi de l'occupation des places dans le temps, pour le gestionnaire : l'historisation (un relevé par zone
 * à intervalle régulier, voir {@link HistorisationOccupation}) et l'historique de chaque place, enregistré à chaque
 * changement de statut (voir {@link #changerStatut}).
 */
@Service
@Transactional(readOnly = true)
public class OccupationService {

    private final ReleveOccupationRepository releveRepository;
    private final PlaceRepository placeRepository;
    private final ZoneRepository zoneRepository;
    private final ChangementStatutPlaceRepository changementRepository;

    public OccupationService(ReleveOccupationRepository releveRepository, PlaceRepository placeRepository,
                             ZoneRepository zoneRepository, ChangementStatutPlaceRepository changementRepository) {
        this.releveRepository = releveRepository;
        this.placeRepository = placeRepository;
        this.zoneRepository = zoneRepository;
        this.changementRepository = changementRepository;
    }

    /**
     * Change le statut d'une place et l'inscrit dans son historique. Sans effet si la place a déjà ce statut.
     * Tout changement de {@code place.statut} passe par ici, sinon l'historique de la place serait faux.
     */
    @Transactional
    public void changerStatut(Place place, StatutPlace statut, LocalDateTime date) {
        if (place.getStatut() == statut) return;
        place.setStatut(statut);
        changementRepository.save(new ChangementStatutPlace(place, date.truncatedTo(ChronoUnit.SECONDS), statut));
    }

    /**
     * Relève l'occupation de chaque zone à {@code maintenant} (à la minute). Sans effet si un relevé existe déjà pour
     * cette minute : relancé, le traitement ne crée pas de doublon.
     *
     * @return le nombre de zones relevées
     */
    @Transactional
    public int historiser(LocalDateTime maintenant) {
        LocalDateTime instant = maintenant.truncatedTo(ChronoUnit.MINUTES);
        if (releveRepository.existsByDateReleve(instant)) return 0;

        Map<Long, Map<StatutPlace, Long>> parZone = new HashMap<>();
        for (CompteurStatutPlaces compteur : placeRepository.compterParZoneEtStatut()) {
            parZone.computeIfAbsent(compteur.getZoneId(), cle -> new EnumMap<>(StatutPlace.class))
                    .put(compteur.getStatut(), compteur.getTotal());
        }
        List<ReleveOccupation> releves = new ArrayList<>();
        for (Zone zone : zoneRepository.findAll()) {
            Map<StatutPlace, Long> statuts = parZone.getOrDefault(zone.getId(), Map.of());
            releves.add(new ReleveOccupation(zone, instant,
                    statuts.getOrDefault(StatutPlace.LIBRE, 0L).intValue(),
                    statuts.getOrDefault(StatutPlace.OCCUPEE, 0L).intValue(),
                    statuts.getOrDefault(StatutPlace.RESERVEE, 0L).intValue(),
                    statuts.getOrDefault(StatutPlace.HORS_SERVICE, 0L).intValue()));
        }
        releveRepository.saveAll(releves);
        return releves.size();
    }
}
