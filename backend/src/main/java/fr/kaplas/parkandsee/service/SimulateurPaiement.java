package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.MoyenPaiement;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Paiement simulé (US2) : aucun prestataire n'est appelé et rien n'est débité.
 * Le résultat dépend de la carte de test utilisée. Le numéro de carte n'est ni conservé, ni journalisé,
 * ni recopié dans un message.
 */
@Component
public class SimulateurPaiement {

    /** Cartes de test : acceptée, refusée par la banque, erreur technique. */
    public static final String CARTE_ACCEPTEE = "4242424242424242";
    public static final String CARTE_REFUSEE = "4000000000000002";
    public static final String CARTE_ERREUR_TECHNIQUE = "4000000000000119";

    /**
     * Autorise le paiement et renvoie la référence de la transaction simulée.
     *
     * @throws PaiementRefuseException       carte refusée, absente ou qui n'est pas une carte de test
     * @throws PaiementIndisponibleException erreur technique simulée
     */
    public String autoriser(MoyenPaiement moyen, String numeroCarte) {
        if (moyen == MoyenPaiement.CB) {
            String chiffres = numeroCarte == null ? "" : numeroCarte.replaceAll("[\\s-]", "");
            if (chiffres.isEmpty()) {
                throw new PaiementRefuseException("Le numéro de carte est manquant.");
            }
            if (!chiffres.matches("\\d{13,19}")) {
                throw new PaiementRefuseException("Le numéro de carte n'est pas valide.");
            }
            switch (chiffres) {
                case CARTE_ACCEPTEE -> { }
                case CARTE_REFUSEE -> throw new PaiementRefuseException("La carte a été refusée par la banque.");
                case CARTE_ERREUR_TECHNIQUE -> throw new PaiementIndisponibleException(
                        "Le service de paiement est momentanément indisponible. Aucun montant n'a été débité.");
                default -> throw new PaiementRefuseException(
                        "Cette carte n'est pas reconnue : seul un moyen de paiement de test est accepté.");
            }
        }
        return "SIMU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
