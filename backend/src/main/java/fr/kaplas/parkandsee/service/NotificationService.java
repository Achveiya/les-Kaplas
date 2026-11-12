/**
 * Service de notification par e-mail
 * User Story : US5 – Réserver une place à l'avance (SCRUM-60)
 * 
 * Assure le traitement asynchrone (@Async) et l'envoi des e-mails de confirmation
 * de réservation aux conducteurs. 
 * Traçabilité garantie par enregistrement dans les logs applicatifs (SLF4J) et 
 * expédition effective via Spring JavaMailSender lorsque celui-ci est configuré.
 */

package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Reservation;
import fr.kaplas.parkandsee.domain.Utilisateur;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy à HH:mm");

    @Autowired(required = false)
    private JavaMailSender mailSender;

    /**
     * Envoie la notification de confirmation de réservation.
     * Utilise @Async pour ne pas bloquer la réponse de l'API REST.
     */
    @Async
    public void envoyerConfirmationReservation(Reservation reservation) {
        try {
            Utilisateur dest = reservation.getUtilisateur();
            String mailDestinataire = dest.getEmail();
            String sujet = "Confirmation de votre réservation " + reservation.getReference() + " - Park & See";

            String messageTxt = String.format(
                "Bonjour %s %s,\n\n" +
                "Votre réservation de stationnement a bien été confirmée !\n\n" +
                "Détails de la réservation :\n" +
                "- Référence : %s\n" +
                "- Parking : %s (%s)\n" +
                "- Place : Place n°%s (Zone %s, Niveau %s)\n" +
                "- Arrivée prévue : %s\n" +
                "- Présentation requise avant : %s\n" +
                "- Véhicule : %s\n\n" +
                "Le créneau est payé : rien à régler à votre arrivée. Annulation remboursée jusqu'à 30 minutes avant l'arrivée.\n\n" +
                "L'équipe Park & See",
                dest.getPrenom(), dest.getNom(),
                reservation.getReference(),
                reservation.getPlace().getZone().getParking().getNom(),
                reservation.getPlace().getZone().getParking().getAdresse(),
                reservation.getPlace().getNumero(),
                reservation.getPlace().getZone().getCode(),
                reservation.getPlace().getZone().getNiveau(),
                reservation.getDebut().format(FORMAT_DATE),
                reservation.getLimitePresentation().format(FORMAT_DATE),
                reservation.getVehicule().getImmatriculation()
            );

            // 1. Notification dans les logs (toujours actif pour les tests/démos)
            log.info("[NOTIFICATION RESERVATION] Envoi mail à <{}> | Ref: {}\n{}", 
                    mailDestinataire, reservation.getReference(), messageTxt);

            // 2. Envoi réel par e-mail si JavaMailSender est configuré
            if (mailSender != null) {
                SimpleMailMessage mail = new SimpleMailMessage();
                mail.setFrom("Park & See <noreply@parkandsee.local>");
                mail.setTo(mailDestinataire);
                mail.setSubject(sujet);
                mail.setText(messageTxt);
                mailSender.send(mail);
                log.info("[NOTIFICATION RESERVATION] E-mail envoyé avec succès à {}", mailDestinataire);
            }
        } catch (Exception e) {
            log.error("[NOTIFICATION RESERVATION] Échec de la notification : {}", e.getMessage());
        }
    }

    /**
     * Avis d'amende au conducteur (propriétaire du véhicule ou payeur du stationnement) dès la verbalisation : il la
     * retrouve aussi dans « Mon compte » et peut la payer en ligne. Valeurs simples : appel asynchrone hors transaction.
     */
    @Async
    public void envoyerAvisAmende(String email, String prenom, String reference, String plaque, String motif,
                                  String montant, String lieu, String date) {
        try {
            String sujet = "Avis d'amende " + reference + " - Park & See";
            String message = String.format(
                    "Bonjour %s,\n\nUne infraction a été constatée pour le véhicule %s.\n\n"
                            + "- Référence : %s\n- Motif : %s\n- Lieu : %s\n- Date : %s\n- Montant : %s €\n\n"
                            + "Vous pouvez la payer dans l'application, rubrique « Mon compte » → « Mes amendes ».\n\n"
                            + "L'équipe Park & See", prenom, plaque, reference, motif, lieu, date, montant);
            log.info("[NOTIFICATION AMENDE] Envoi mail à <{}> | Ref: {}\n{}", email, reference, message);
            if (mailSender != null) {
                SimpleMailMessage mail = new SimpleMailMessage();
                mail.setFrom("Park & See <noreply@parkandsee.local>");
                mail.setTo(email);
                mail.setSubject(sujet);
                mail.setText(message);
                mailSender.send(mail);
            }
        } catch (Exception e) {
            log.error("[NOTIFICATION AMENDE] Échec de la notification : {}", e.getMessage());
        }
    }
}