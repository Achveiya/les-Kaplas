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
                "Pour rappel, la réservation est gratuite. Le stationnement sera réglé à votre arrivée.\n\n" +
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
}