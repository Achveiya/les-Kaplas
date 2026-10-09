package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Stationnement;
import fr.kaplas.parkandsee.domain.StatutStationnement;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.StationnementRepository;
import fr.kaplas.parkandsee.repository.VehiculeRepository;
import fr.kaplas.parkandsee.web.dto.ControleDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * US10 - Contrôle d'un véhicule par sa plaque d'immatriculation : le véhicule est en règle s'il a un stationnement
 * payé dont la fin n'est pas dépassée, en infraction sinon. Le contrôle ne fait que lire : il ne crée aucune
 * verbalisation et ne modifie aucun stationnement.
 */
@Service
@Transactional(readOnly = true)
public class ControleService {

    /** Plaque française actuelle (SIV), une fois les espaces et les tirets retirés : AA123AA. */
    private static final Pattern PLAQUE = Pattern.compile("^[A-Z]{2}\\d{3}[A-Z]{2}$");
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter JOUR_ET_HEURE = DateTimeFormatter.ofPattern("dd/MM 'à' HH:mm");

    private final VehiculeRepository vehiculeRepository;
    private final StationnementRepository stationnementRepository;

    public ControleService(VehiculeRepository vehiculeRepository, StationnementRepository stationnementRepository) {
        this.vehiculeRepository = vehiculeRepository;
        this.stationnementRepository = stationnementRepository;
    }

    /**
     * Vérifie une plaque telle que l'agent l'a saisie (majuscules ou minuscules, avec ou sans tirets).
     * 400 si son format est invalide ; 404 si aucun véhicule ne la porte.
     */
    public ControleDto verifierPlaque(String saisie) {
        String plaque = normaliser(saisie);
        Vehicule vehicule = vehiculeRepository.findByImmatriculation(plaque)
                .orElseThrow(() -> new ControleException(HttpStatus.NOT_FOUND, "VEHICULE_INCONNU",
                        "Aucun véhicule correspondant à la plaque " + plaque + " n'a été trouvé."));

        LocalDateTime maintenant = LocalDateTime.now();
        List<Stationnement> stationnements = stationnementRepository.findByVehiculeId(vehicule.getId());

        // En règle : un stationnement payé dont la fin n'est pas dépassée (le plus long, s'il y en a plusieurs).
        Optional<Stationnement> valide = stationnements.stream()
                .filter(s -> StationnementService.statutEffectif(s, maintenant) == StatutStationnement.EN_COURS)
                .max(Comparator.comparing(Stationnement::getFinPrevue));
        if (valide.isPresent()) {
            return resultat(vehicule, ControleDto.EN_REGLE, null, null, valide.get(), maintenant);
        }

        // En infraction : le stationnement expiré le plus récent, ou aucun stationnement à contrôler.
        Optional<Stationnement> expire = stationnements.stream()
                .filter(s -> StationnementService.statutEffectif(s, maintenant) == StatutStationnement.EXPIRE)
                .max(Comparator.comparing(Stationnement::getFinPrevue));
        if (expire.isPresent()) {
            LocalDateTime fin = expire.get().getFinPrevue();
            String depuis = fin.toLocalDate().equals(maintenant.toLocalDate())
                    ? fin.format(HEURE) : "le " + fin.format(JOUR_ET_HEURE);
            return resultat(vehicule, ControleDto.EN_INFRACTION, ControleDto.MOTIF_STATIONNEMENT_EXPIRE,
                    "Stationnement expiré depuis " + depuis + ".", expire.get(), maintenant);
        }
        return resultat(vehicule, ControleDto.EN_INFRACTION, ControleDto.MOTIF_AUCUN_STATIONNEMENT,
                "Aucun stationnement payé en cours pour ce véhicule.", null, maintenant);
    }

    /** "ab 123-cd" -> "AB-123-CD" ; 400 si la saisie n'a pas le format d'une plaque. */
    static String normaliser(String saisie) {
        String compacte = saisie == null ? "" : saisie.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (!PLAQUE.matcher(compacte).matches()) {
            throw new ControleException(HttpStatus.BAD_REQUEST, "PLAQUE_INVALIDE",
                    "Le format de la plaque est invalide. Corrigez-la : le format attendu est AA-123-AA.");
        }
        return compacte.substring(0, 2) + "-" + compacte.substring(2, 5) + "-" + compacte.substring(5);
    }

    private static ControleDto resultat(Vehicule vehicule, String statut, String motif, String messageMotif,
                                        Stationnement stationnement, LocalDateTime maintenant) {
        boolean infraction = ControleDto.EN_INFRACTION.equals(statut);
        Zone zone = stationnement == null ? null : stationnement.getPlace().getZone();
        return new ControleDto(vehicule.getImmatriculation(), vehicule.getType(), statut, motif, messageMotif,
                infraction,
                zone == null ? null : zone.getParking().getNom(),
                zone == null ? null : zone.getCode(),
                zone == null ? null : zone.getNiveau(),
                stationnement == null ? null : stationnement.getPlace().getNumero(),
                stationnement == null ? null : stationnement.getDebut().truncatedTo(ChronoUnit.SECONDS),
                stationnement == null ? null : stationnement.getFinPrevue().truncatedTo(ChronoUnit.SECONDS),
                maintenant.truncatedTo(ChronoUnit.SECONDS));
    }
}
