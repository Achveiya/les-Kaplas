package fr.kaplas.parkandsee.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Active les traitements planifiés du serveur : la relance des transmissions d'infractions (US13,
 * {@link RelanceTransmissions}), l'expiration des réservations (US5, {@link ExpirationReservations}) et
 * l'historisation de l'occupation (US12, {@link HistorisationOccupation}).
 *
 * Tous sont coupés ensemble par {@code parkandsee.taches-planifiees.active=false} : c'est le cas dans les tests, qui
 * appellent eux-mêmes les traitements au moment voulu.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "parkandsee.taches-planifiees.active", havingValue = "true", matchIfMissing = true)
public class ConfigurationTachesPlanifiees {
}
