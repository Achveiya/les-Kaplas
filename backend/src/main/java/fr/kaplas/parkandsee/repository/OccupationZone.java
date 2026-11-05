package fr.kaplas.parkandsee.repository;

/**
 * Projection (Jira US13 - tableau de bord analytique) : les relevés d'occupation d'une zone sur une période,
 * additionnés. {@code prises} : places occupées ou réservées ; {@code enService} : places hors places hors service.
 */
public interface OccupationZone {

    Long getZoneId();

    Long getPrises();

    Long getEnService();
}
