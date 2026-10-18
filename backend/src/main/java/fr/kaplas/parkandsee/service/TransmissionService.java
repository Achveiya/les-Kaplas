package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.StatutTransmission;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.web.dto.InfractionDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * US13 - Envoi d'une infraction enregistrée à l'API de verbalisation à distance, et relance de celles qui n'ont pas
 * pu être envoyées.
 *
 * Une infraction n'est envoyée que si elle est EN_ATTENTE ; une infraction TRANSMISE ou REJETEE est renvoyée telle
 * quelle. Une infraction en ECHEC (tentatives épuisées) peut être renvoyée à la main par un agent.
 */
@Service
public class TransmissionService {

    private static final Logger log = LoggerFactory.getLogger(TransmissionService.class);

    private final InfractionRepository infractionRepository;
    private final ApiVerbalisationDistante apiDistante;
    private final int tentativesMax;
    private final long delaiRelanceMs;

    public TransmissionService(InfractionRepository infractionRepository, ApiVerbalisationDistante apiDistante,
                               @Value("${parkandsee.verbalisation.tentatives-max:5}") int tentativesMax,
                               @Value("${parkandsee.verbalisation.relance.delai-ms:60000}") long delaiRelanceMs) {
        this.infractionRepository = infractionRepository;
        this.apiDistante = apiDistante;
        this.tentativesMax = tentativesMax;
        this.delaiRelanceMs = delaiRelanceMs;
    }

    /** Envoie l'infraction si elle est en attente, et renvoie son état. 404 si elle n'existe pas. */
    @Transactional
    public InfractionDto transmettre(Long infractionId) {
        Infraction infraction = charger(infractionId);
        if (infraction.getStatutTransmission() == StatutTransmission.EN_ATTENTE) {
            envoyer(infraction);
        }
        return InfractionService.versDto(infraction);
    }

    /**
     * Renvoi demandé par un agent : une tentative de plus, pour une infraction en attente ou en échec. Si le service
     * distant ne répond toujours pas, une infraction en échec y reste (la relance automatique ne la reprend pas).
     * 409 si elle est déjà transmise ou rejetée.
     */
    @Transactional
    public InfractionDto retransmettre(Long infractionId) {
        Infraction infraction = charger(infractionId);
        StatutTransmission statut = infraction.getStatutTransmission();
        if (statut == StatutTransmission.TRANSMISE || statut == StatutTransmission.REJETEE) {
            throw new ControleException(HttpStatus.CONFLICT, "DEJA_TRAITEE", statut == StatutTransmission.TRANSMISE
                    ? "Cette infraction a déjà été transmise (avis " + infraction.getReferenceExterne() + ")."
                    : "Cette infraction a été refusée par le service distant : elle ne peut pas être renvoyée.");
        }
        envoyer(infraction);
        return InfractionService.versDto(infraction);
    }

    @Transactional(readOnly = true)
    public InfractionDto trouver(Long infractionId) {
        return InfractionService.versDto(charger(infractionId));
    }

    /** Les infractions en attente dont la dernière tentative date d'au moins le délai de relance (20 au plus). */
    @Transactional(readOnly = true)
    public List<Long> aRelancer() {
        return infractionRepository.aRelancer(StatutTransmission.EN_ATTENTE,
                LocalDateTime.now().minus(Duration.ofMillis(delaiRelanceMs)), PageRequest.of(0, 20));
    }

    private void envoyer(Infraction infraction) {
        infraction.nouvelleTentative(LocalDateTime.now());
        try {
            ApiVerbalisationDistante.Reponse reponse = apiDistante.transmettre(demande(infraction));
            if (reponse.acceptee()) {
                infraction.marquerTransmise(reponse.numeroAvis());
            } else {
                infraction.marquerRejetee(reponse.message());
                log.warn("Infraction {} refusée par le service distant : {}", infraction.getId(), reponse.message());
            }
        } catch (RuntimeException erreur) {
            // Coupure, délai dépassé, erreur serveur ou réponse illisible : on réessaiera.
            boolean derniere = infraction.getTentativesTransmission() >= tentativesMax;
            infraction.marquerEchecTemporaire(erreur instanceof ApiVerbalisationIndisponibleException
                    ? erreur.getMessage() : "Erreur technique lors de l'envoi au service distant.", derniere);
            log.warn("Envoi de l'infraction {} impossible (tentative {}/{}) : {}", infraction.getId(),
                    infraction.getTentativesTransmission(), tentativesMax, erreur.getMessage());
        }
    }

    private Infraction charger(Long infractionId) {
        return infractionRepository.findAvecDetailsById(infractionId).orElseThrow(() -> new ControleException(
                HttpStatus.NOT_FOUND, "INFRACTION_INCONNUE", "Infraction introuvable : " + infractionId + "."));
    }

    private static ApiVerbalisationDistante.Demande demande(Infraction infraction) {
        Zone zone = infraction.getZone();
        String lieu = zone.getParking().getNom() + ", zone " + zone.getCode() + ", niveau " + zone.getNiveau()
                + (infraction.getPlace() == null ? "" : ", place " + infraction.getPlace().getNumero());
        return new ApiVerbalisationDistante.Demande(referenceInterne(infraction), infraction.getImmatriculation(),
                infraction.getMotif().name(), infraction.getDateInfraction(), infraction.getMontant(),
                zone.getParking().getAdresse(), lieu, infraction.getAgent().getNumeroBadge());
    }

    /** "PS-000042" : identifiant stable de l'infraction, clé d'idempotence pour l'API distante. */
    static String referenceInterne(Infraction infraction) {
        return String.format("PS-%06d", infraction.getId());
    }
}
