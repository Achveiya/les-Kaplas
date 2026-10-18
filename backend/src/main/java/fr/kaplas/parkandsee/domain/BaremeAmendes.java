package fr.kaplas.parkandsee.domain;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

/**
 * US13 - Montant de l'amende selon le motif, fixé par le serveur (jamais reçu du navigateur).
 * Valeurs de démonstration, proches des montants français : forfait post-stationnement de 35 €, amende de
 * 135 € pour une place réservée (PMR, recharge) occupée sans droit.
 */
public final class BaremeAmendes {

    private static final Map<MotifInfraction, BigDecimal> MONTANTS = new EnumMap<>(MotifInfraction.class);

    static {
        MONTANTS.put(MotifInfraction.STATIONNEMENT_EXPIRE, new BigDecimal("35.00"));
        MONTANTS.put(MotifInfraction.AUCUN_STATIONNEMENT, new BigDecimal("35.00"));
        MONTANTS.put(MotifInfraction.STATIONNEMENT_GENANT, new BigDecimal("35.00"));
        MONTANTS.put(MotifInfraction.PLACE_NON_AUTORISEE, new BigDecimal("135.00"));
        MONTANTS.put(MotifInfraction.AUTRE, new BigDecimal("35.00"));
    }

    private BaremeAmendes() {
    }

    public static BigDecimal montant(MotifInfraction motif) {
        return MONTANTS.get(motif);
    }
}
