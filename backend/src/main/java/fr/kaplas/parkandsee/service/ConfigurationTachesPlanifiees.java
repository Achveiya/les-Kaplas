package fr.kaplas.parkandsee.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * US13 - Active la relance planifiée des transmissions ({@link RelanceTransmissions}). Coupée par
 * {@code parkandsee.verbalisation.relance.active=false} (tests).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "parkandsee.verbalisation.relance.active", havingValue = "true", matchIfMissing = true)
public class ConfigurationRelance {
}
