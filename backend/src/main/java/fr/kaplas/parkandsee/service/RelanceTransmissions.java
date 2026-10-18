package fr.kaplas.parkandsee.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * US13 - Relance automatique : toutes les minutes (propriété {@code parkandsee.verbalisation.relance.delai-ms}),
 * renvoie à l'API distante les infractions restées en attente. Chaque infraction est envoyée dans sa propre
 * transaction : une erreur sur l'une n'empêche pas les autres.
 *
 * La planification est activée par {@link ConfigurationTachesPlanifiees} ; elle est coupée dans les tests
 * ({@code parkandsee.taches-planifiees.active=false}), qui appellent {@link #relancer()} eux-mêmes.
 */
@Component
public class RelanceTransmissions {

    private static final Logger log = LoggerFactory.getLogger(RelanceTransmissions.class);

    private final TransmissionService transmissionService;

    public RelanceTransmissions(TransmissionService transmissionService) {
        this.transmissionService = transmissionService;
    }

    @Scheduled(initialDelayString = "${parkandsee.verbalisation.relance.delai-ms:60000}",
            fixedDelayString = "${parkandsee.verbalisation.relance.delai-ms:60000}")
    public void relancer() {
        List<Long> ids = transmissionService.aRelancer();
        if (!ids.isEmpty()) {
            log.info("Relance de {} infraction(s) en attente de transmission", ids.size());
        }
        for (Long id : ids) {
            try {
                transmissionService.transmettre(id);
            } catch (RuntimeException erreur) {
                log.error("Relance de l'infraction {} impossible", id, erreur);
            }
        }
    }
}
