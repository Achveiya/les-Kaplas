package fr.kaplas.parkandsee.service;

import com.stripe.exception.CardException;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.net.RequestOptions;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import java.math.BigDecimal;
import java.math.RoundingMode;

import fr.kaplas.parkandsee.domain.MoyenPaiement;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Paiement par carte (US2). Le résultat dépend de la carte de test utilisée (acceptée, refusée, erreur technique).
 * Le numéro de carte n'est ni conservé, ni journalisé, ni recopié dans un message, ni envoyé à un prestataire.
 *
 * Avec une clé Stripe de test ({@code STRIPE_SECRET_KEY}, lue dans backend/.env.local), chaque paiement accepté
 * crée en plus un vrai paiement Stripe en mode test (moyen de paiement de test {@code pm_card_visa}, aucun débit
 * réel) : il apparaît dans le tableau de bord Stripe, et sa référence est l'identifiant Stripe ({@code pi_…}).
 * Un remboursement passe alors aussi par Stripe. Sans clé (tests, CI), tout reste simulé.
 */
@Component
public class SimulateurPaiement {

    private static final Logger log = LoggerFactory.getLogger(SimulateurPaiement.class);

    private final String cleStripe;

    public SimulateurPaiement(@Value("${parkandsee.stripe.cle:}") String cleStripe) {
        this.cleStripe = cleStripe == null ? "" : cleStripe.trim();
    }

    /** Vrai si les paiements passent par Stripe (mode test). */
    public boolean stripeActif() {
        return cleStripe.startsWith("sk_test_");
    }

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
        return autoriser(moyen, numeroCarte, null, null);
    }

    /**
     * Comme {@link #autoriser(MoyenPaiement, String)}, et avec Stripe actif, encaisse {@code montant} (en euros) par un
     * paiement Stripe de test ; renvoie alors l'identifiant Stripe.
     */
    public String autoriser(MoyenPaiement moyen, String numeroCarte, BigDecimal montant, String description) {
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
        if (stripeActif() && montant != null) {
            return encaisserAvecStripe(montant, description);
        }
        return "SIMU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /** Rembourse en entier un paiement passé par Stripe ; sans effet pour un paiement simulé. */
    public void rembourser(String reference) {
        if (!stripeActif() || reference == null || !reference.startsWith("pi_")) return;
        try {
            Refund remboursement = Refund.create(RefundCreateParams.builder().setPaymentIntent(reference).build(), options());
            log.info("Remboursement Stripe {} pour {}", remboursement.getId(), reference);
        } catch (StripeException e) {
            log.warn("Remboursement Stripe impossible pour {} : {}", reference, e.getMessage());
            throw new PaiementIndisponibleException("Le remboursement n'a pas pu être effectué : réessayez dans un instant.");
        }
    }

    private String encaisserAvecStripe(BigDecimal montant, String description) {
        try {
            PaymentIntent paiement = PaymentIntent.create(PaymentIntentCreateParams.builder()
                    .setAmount(montant.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact())
                    .setCurrency("eur")
                    .setDescription(description == null ? "Park & See" : description)
                    // Moyen de paiement de test fourni par Stripe : le vrai numéro de carte ne quitte jamais le serveur.
                    .setPaymentMethod("pm_card_visa")
                    .setConfirm(true)
                    .setAutomaticPaymentMethods(PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                            .setEnabled(true)
                            .setAllowRedirects(PaymentIntentCreateParams.AutomaticPaymentMethods.AllowRedirects.NEVER)
                            .build())
                    .build(), options());
            log.info("Paiement Stripe (mode test) {} : {} EUR", paiement.getId(), montant);
            return paiement.getId();
        } catch (CardException e) {
            throw new PaiementRefuseException("La carte a été refusée par la banque.");
        } catch (StripeException e) {
            log.warn("Stripe indisponible : {}", e.getMessage());
            throw new PaiementIndisponibleException(
                    "Le service de paiement est momentanément indisponible. Aucun montant n'a été débité.");
        }
    }

    private RequestOptions options() {
        return RequestOptions.builder().setApiKey(cleStripe).build();
    }
}
