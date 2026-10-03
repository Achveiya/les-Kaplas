package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Parking;
import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.web.dto.StationnementDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** US4 / US17 - Suivi d'un stationnement en cours : expiration et prolongation. */
@Service
@Transactional(readOnly = true)
public class StationnementService {

    private final StationnementRepository stationnementRepository;

    public StationnementService(StationnementRepository stationnementRepository) {
        this.stationnementRepository = stationnementRepository;
    }

    /** Un stationnement, avec le statut "expiré" si sa fin prévue est dépassée. */
    public StationnementDto trouver(Long stationnementId) {
        return versDto(charger(stationnementId), LocalDateTime.now());
    }

    /** Repousse la fin prévue d'un stationnement encore en cours ; refusé s'il est expiré ou terminé. */
    @Transactional
    public StationnementDto prolonger(Long stationnementId, int minutes) {
        Stationnement stationnement = charger(stationnementId);
        LocalDateTime maintenant = LocalDateTime.now();
        if (statutEffectif(stationnement, maintenant) != StatutStationnement.EN_COURS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ce stationnement est terminé : il ne peut plus être prolongé.");
        }
        stationnement.setFinPrevue(stationnement.getFinPrevue().plusMinutes(minutes));
        return versDto(stationnement, maintenant);
    }

    private Stationnement charger(Long stationnementId) {
        return stationnementRepository.findById(stationnementId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Stationnement introuvable : " + stationnementId));
    }

    private static StatutStationnement statutEffectif(Stationnement stationnement, LocalDateTime maintenant) {
        boolean finDepassee = !stationnement.getFinPrevue().isAfter(maintenant);
        return stationnement.getStatut() == StatutStationnement.EN_COURS && finDepassee
                ? StatutStationnement.EXPIRE
                : stationnement.getStatut();
    }

    /** Les heures sont arrondies à la seconde : c'est le format de date que tous les navigateurs savent lire. */
    private static StationnementDto versDto(Stationnement stationnement, LocalDateTime maintenant) {
        Zone zone = stationnement.getPlace().getZone();
        Parking parking = zone.getParking();
        return new StationnementDto(stationnement.getId(), statutEffectif(stationnement, maintenant),
                stationnement.getDebut().truncatedTo(ChronoUnit.SECONDS),
                stationnement.getFinPrevue().truncatedTo(ChronoUnit.SECONDS),
                stationnement.getPlace().getNumero(), zone.getCode(), zone.getNiveau(),
                parking.getId(), parking.getNom(), parking.getTarifHoraire(),
                stationnement.getVehicule().getImmatriculation());
    }
}
