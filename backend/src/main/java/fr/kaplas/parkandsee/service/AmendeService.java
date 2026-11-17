package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.MoyenPaiement;
import fr.kaplas.parkandsee.domain.StatutInfraction;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.web.dto.InfractionDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Amendes du conducteur : il retrouve les infractions relevées sur son véhicule (ou sur un de ses stationnements) et
 * les paie en ligne, par le même paiement que le stationnement (Stripe en mode test si la clé est fournie). Une amende
 * payée passe au statut PAYEE et ne peut plus être payée ; une amende contestée ou annulée n'est pas payable.
 */
@Service
public class AmendeService {

    private static final Logger log = LoggerFactory.getLogger(AmendeService.class);

    private final InfractionRepository infractionRepository;
    private final SimulateurPaiement paiement;

    public AmendeService(InfractionRepository infractionRepository, SimulateurPaiement paiement) {
        this.infractionRepository = infractionRepository;
        this.paiement = paiement;
    }

    @Transactional(readOnly = true)
    public List<InfractionDto> amendesDe(Long utilisateurId) {
        return infractionRepository.amendesDe(utilisateurId).stream().map(InfractionService::versDto).toList();
    }

    @Transactional
    public InfractionDto payer(Long infractionId, Long utilisateurId, MoyenPaiement moyen, String numeroCarte) {
        Infraction amende = infractionRepository.amendesDe(utilisateurId).stream()
                .filter(i -> i.getId().equals(infractionId)).findFirst()
                .orElseThrow(() -> new AmendeException(HttpStatus.NOT_FOUND, "AMENDE_INCONNUE", "Amende introuvable."));
        if (amende.getStatut() == StatutInfraction.PAYEE) {
            throw new AmendeException(HttpStatus.CONFLICT, "AMENDE_DEJA_PAYEE", "Cette amende est déjà payée.");
        }
        if (amende.getStatut() != StatutInfraction.EMISE) {
            throw new AmendeException(HttpStatus.CONFLICT, "AMENDE_NON_PAYABLE",
                    "Cette amende est contestée ou annulée : elle ne se paie pas en ligne.");
        }
        if (moyen == null) {
            throw new AmendeException(HttpStatus.BAD_REQUEST, "PAIEMENT_REQUIS", "Choisissez un moyen de paiement.");
        }
        String reference = paiement.autoriser(moyen, numeroCarte, amende.getMontant(),
                "Park & See · amende PS-" + String.format("%06d", amende.getId()));
        amende.payer(reference, LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        log.info("Amende PS-{} payée : {} EUR, référence {}", String.format("%06d", amende.getId()), amende.getMontant(), reference);
        return InfractionService.versDto(amende);
    }
}
