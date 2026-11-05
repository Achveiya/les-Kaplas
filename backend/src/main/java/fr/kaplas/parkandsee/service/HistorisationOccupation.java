package fr.kaplas.parkandsee.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * US12 - Historisation de l'occupation : à intervalle régulier (tous les quarts d'heure par défaut, propriété
 * {@code parkandsee.occupation.historisation.cron}), relève le nombre de places libres, occupées, réservées et hors
 * service de chaque zone. Cela se fait même si personne n'ouvre l'application.
 *
 * Les relevés tombent sur des heures rondes (h 00, h 15, h 30, h 45) : les points du graphique sont réguliers.
 *
 * La planification est activée par {@link ConfigurationTachesPlanifiees} ; elle est coupée dans les tests, qui
 * appellent {@link #historiser(LocalDateTime)} avec l'heure voulue.
 */
@Component
public class HistorisationOccupation {

    private static final Logger log = LoggerFactory.getLogger(HistorisationOccupation.class);

    private final OccupationService occupationService;

    public HistorisationOccupation(OccupationService occupationService) {
        this.occupationService = occupationService;
    }

    @Scheduled(cron = "${parkandsee.occupation.historisation.cron:0 */15 * * * *}")
    public void historiser() {
        historiser(LocalDateTime.now());
    }

    /**
     * Relève l'occupation de toutes les zones à {@code maintenant}.
     *
     * @return le nombre de zones relevées (0 si ce passage avait déjà eu lieu)
     */
    public int historiser(LocalDateTime maintenant) {
        try {
            int zones = occupationService.historiser(maintenant);
            log.debug("Occupation historisée : {} zone(s)", zones);
            return zones;
        } catch (RuntimeException erreur) {
            // Un relevé manqué laisse un trou dans le graphique, sans empêcher le passage suivant.
            log.error("Historisation de l'occupation impossible", erreur);
            return 0;
        }
    }
}
