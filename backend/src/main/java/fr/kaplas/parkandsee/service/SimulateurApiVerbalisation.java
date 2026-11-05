package fr.kaplas.parkandsee.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Year;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * US13 - API de verbalisation à distance <strong>factice</strong> : aucun service extérieur n'est appelé et aucun
 * avis réel n'est émis. Comme les cartes de test du paiement, le résultat dépend de la plaque :
 *
 * <ul>
 *   <li>{@code RJ-400-RJ} : avis refusé (plaque inconnue du fichier des immatriculations) ;</li>
 *   <li>{@code ER-500-ER} : service indisponible à chaque envoi (l'infraction reste en attente puis passe en échec) ;</li>
 *   <li>toute autre plaque : avis accepté, avec un numéro {@code SIMU-AVIS-2026-000001}.</li>
 * </ul>
 *
 * Il respecte le contrat d'idempotence : une même référence interne renvoyée rend le même numéro d'avis.
 * {@link #simulerPanne(boolean)} rend tout le service indisponible (tests, démonstration d'une coupure).
 */
@Component
public class SimulateurApiVerbalisation implements ApiVerbalisationDistante {

    public static final String PLAQUE_REFUSEE = "RJ-400-RJ";
    public static final String PLAQUE_INDISPONIBLE = "ER-500-ER";

    private static final Logger log = LoggerFactory.getLogger(SimulateurApiVerbalisation.class);

    private final Map<String, String> avisParReference = new ConcurrentHashMap<>();
    private final AtomicLong compteur = new AtomicLong();
    private final AtomicBoolean enPanne = new AtomicBoolean();

    @Override
    public Reponse transmettre(Demande demande) {
        if (enPanne.get() || PLAQUE_INDISPONIBLE.equals(demande.immatriculation())) {
            throw new ApiVerbalisationIndisponibleException(
                    "Le service de verbalisation à distance ne répond pas (simulation).");
        }
        if (PLAQUE_REFUSEE.equals(demande.immatriculation())) {
            return Reponse.refusee("Plaque inconnue du fichier des immatriculations : avis refusé (simulation).");
        }
        String numero = avisParReference.computeIfAbsent(demande.referenceInterne(),
                reference -> "SIMU-AVIS-" + Year.now().getValue() + "-" + String.format("%06d", compteur.incrementAndGet()));
        log.info("Avis simulé {} pour l'infraction {} ({}, {} €)", numero, demande.referenceInterne(),
                demande.motif(), demande.montant());
        return Reponse.acceptee(numero);
    }

    /** Rend tout le service indisponible (vrai) ou le rétablit (faux). */
    public void simulerPanne(boolean panne) {
        enPanne.set(panne);
    }
}
