package fr.kaplas.parkandsee.repository;

import java.math.BigDecimal;

/** Projection (tableau de bord de l'agent) : nombre d'infractions et total des montants. */
public interface ResumeInfractions {

    Long getNombre();

    BigDecimal getMontant();
}
