package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.AllocationPlace;
import fr.kaplas.parkandsee.domain.Place;
import fr.kaplas.parkandsee.domain.Zone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * SCRUM-26 - Prévient l'employé quand une place lui est allouée ou que son allocation est révoquée.
 *
 * L'envoi est simulé : le message est écrit dans les journaux du serveur, comme l'e-mail de confirmation de
 * réservation (aucun serveur d'e-mail n'est configuré). Pour un vrai envoi, il suffit de remplacer le corps de
 * {@link #envoyer(String, String, String)} par un {@code JavaMailSender} : le reste de l'application n'a rien à
 * changer. Une méthode qui lève une exception signale un envoi échoué ; {@code AllocationService} la rattrape pour que
 * l'allocation ne soit jamais bloquée par la notification.
 */
@Component
public class NotificationAllocation {

    private static final Logger log = LoggerFactory.getLogger(NotificationAllocation.class);
    private static final DateTimeFormatter FORMAT_DATE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE);

    /** Une place vient d'être allouée à l'employé. */
    public void attribution(AllocationPlace allocation) {
        envoyer(allocation.getEmploye().getEmail(), "Une place de parking vous a été allouée",
                "Bonjour " + allocation.getEmploye().getPrenom() + ", la place " + lieu(allocation) + " vous est allouée du "
                        + FORMAT_DATE.format(allocation.getDebut()) + " au " + FORMAT_DATE.format(allocation.getFin()) + ".");
    }

    /** Le gestionnaire a retiré l'allocation avant sa fin. */
    public void revocation(AllocationPlace allocation) {
        envoyer(allocation.getEmploye().getEmail(), "Votre place de parking n'est plus allouée",
                "Bonjour " + allocation.getEmploye().getPrenom() + ", l'allocation de la place " + lieu(allocation)
                        + " (du " + FORMAT_DATE.format(allocation.getDebut()) + " au " + FORMAT_DATE.format(allocation.getFin())
                        + ") a été retirée par le gestionnaire.");
    }

    /** « A01, zone A, niveau 0, Parking Gare Centrale ». */
    private static String lieu(AllocationPlace allocation) {
        Place place = allocation.getPlace();
        Zone zone = place.getZone();
        return place.getNumero() + ", zone " + zone.getCode() + ", niveau " + zone.getNiveau() + ", "
                + zone.getParking().getNom();
    }

    /** Envoi simulé : le message est journalisé. */
    protected void envoyer(String destinataire, String objet, String message) {
        log.info("[NOTIFICATION ALLOCATION] Envoi d'un e-mail à {} - {} : {}", destinataire, objet, message);
    }
}
