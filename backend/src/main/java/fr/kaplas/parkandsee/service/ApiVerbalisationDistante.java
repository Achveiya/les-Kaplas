package fr.kaplas.parkandsee.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * US13 - API de verbalisation à distance (système de contravention de l'État type ANTAI, ou prestataire de
 * recouvrement). L'application n'en dépend que par cette interface : l'implémentation actuelle est un simulateur
 * ({@link SimulateurApiVerbalisation}) ; un client HTTP vers la vraie API la remplacera sans toucher au reste.
 *
 * Contrat attendu de toute implémentation :
 * <ul>
 *   <li>Idempotence : la même {@code referenceInterne} envoyée deux fois (relance après une coupure) rend le même
 *       numéro d'avis, sans créer de second avis.</li>
 *   <li>Infraction acceptée ou refusée (données invalides) : réponse {@link Reponse}.</li>
 *   <li>Service injoignable, délai dépassé, erreur 5xx : {@link ApiVerbalisationIndisponibleException}, et
 *       l'infraction sera renvoyée plus tard.</li>
 * </ul>
 */
public interface ApiVerbalisationDistante {

    Reponse transmettre(Demande demande);

    /**
     * Ce qui est envoyé : l'avis de contravention, sans aucune donnée personnelle du conducteur (l'API distante
     * retrouve le titulaire du certificat d'immatriculation à partir de la plaque).
     *
     * @param referenceInterne identifiant stable de l'infraction chez nous (clé d'idempotence), ex. "PS-000042"
     * @param badgeAgent       matricule de l'agent verbalisateur ; null s'il n'en a pas
     */
    record Demande(
            String referenceInterne,
            String immatriculation,
            String motif,
            LocalDateTime dateInfraction,
            BigDecimal montant,
            String adresse,
            String lieu,
            String badgeAgent) {
    }

    /**
     * @param acceptee   vrai si l'API a enregistré l'avis
     * @param numeroAvis numéro de l'avis de contravention (si acceptée)
     * @param message    motif du refus (si refusée)
     */
    record Reponse(boolean acceptee, String numeroAvis, String message) {

        public static Reponse acceptee(String numeroAvis) {
            return new Reponse(true, numeroAvis, null);
        }

        public static Reponse refusee(String message) {
            return new Reponse(false, null, message);
        }
    }
}
