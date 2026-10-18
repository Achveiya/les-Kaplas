package fr.kaplas.parkandsee.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * US5 - Expiration automatique des réservations (SCRUM-61) : toutes les minutes (propriété
 * {@code parkandsee.reservation.expiration.delai-ms}), les réservations confirmées dont la limite de présentation
 * est passée sans paiement deviennent "expirées", et leur place redevient libre. Cela se fait même si personne
 * n'ouvre l'application.
 *
 * Chaque réservation est traitée dans sa propre transaction ({@link ReservationService#expirer}) : une erreur sur
 * l'une n'empêche pas les autres. Le traitement est idempotent : relancé, il ne retouche rien.
 *
 * La planification est activée par {@link ConfigurationTachesPlanifiees} ; elle est coupée dans les tests, qui
 * appellent {@link #expirerEchues(LocalDateTime)} avec l'heure voulue.
 */
@Component
public class ExpirationReservations {

    /** Nombre maximal de réservations traitées à chaque passage ; les suivantes le sont au passage d'après. */
    static final int LOT_MAX = 100;

    private static final Logger log = LoggerFactory.getLogger(ExpirationReservations.class);

    private final ReservationService reservationService;

    public ExpirationReservations(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @Scheduled(initialDelayString = "${parkandsee.reservation.expiration.delai-ms:60000}",
            fixedDelayString = "${parkandsee.reservation.expiration.delai-ms:60000}")
    public void expirerEchues() {
        expirerEchues(LocalDateTime.now());
    }

    /**
     * Expire les réservations dont la limite de présentation est atteinte à {@code maintenant}.
     *
     * @return le nombre de réservations expirées par ce passage
     */
    public int expirerEchues(LocalDateTime maintenant) {
        List<Long> echues = reservationService.reservationsEchues(maintenant, LOT_MAX);
        int expirees = 0;
        for (Long id : echues) {
            try {
                if (reservationService.expirer(id, maintenant)) expirees++;
            } catch (RuntimeException erreur) {
                log.error("Expiration de la réservation {} impossible", id, erreur);
            }
        }
        if (expirees > 0) {
            log.info("{} réservation(s) expirée(s) : leurs places sont de nouveau libres", expirees);
        }
        return expirees;
    }
}
