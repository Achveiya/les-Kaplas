package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Infraction;
import fr.kaplas.parkandsee.domain.PhotoInfraction;
import fr.kaplas.parkandsee.repository.InfractionRepository;
import fr.kaplas.parkandsee.repository.PhotoInfractionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Set;

/**
 * Photo de preuve d'une infraction : l'agent la prend avec l'appareil photo de son téléphone au moment de verbaliser.
 * JPEG, PNG ou WebP, 5 Mo au plus ; le type est vérifié sur le contenu lui-même, pas seulement sur l'en-tête envoyé.
 */
@Service
public class PhotoInfractionService {

    public static final int TAILLE_MAX_OCTETS = 5 * 1024 * 1024;
    private static final Set<String> TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private final InfractionRepository infractionRepository;
    private final PhotoInfractionRepository photoRepository;

    public PhotoInfractionService(InfractionRepository infractionRepository, PhotoInfractionRepository photoRepository) {
        this.infractionRepository = infractionRepository;
        this.photoRepository = photoRepository;
    }

    @Transactional
    public void joindre(Long infractionId, byte[] contenu) {
        Infraction infraction = infractionRepository.findById(infractionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Infraction introuvable."));
        if (contenu == null || contenu.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La photo est vide.");
        }
        if (contenu.length > TAILLE_MAX_OCTETS) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "La photo dépasse 5 Mo.");
        }
        String type = typeDe(contenu);
        if (!TYPES.contains(type)) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "La photo doit être en JPEG, PNG ou WebP.");
        }
        LocalDateTime maintenant = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        PhotoInfraction photo = photoRepository.findByInfractionId(infractionId)
                .map(existante -> {
                    existante.remplacer(contenu, type, maintenant);
                    return existante;
                })
                .orElseGet(() -> new PhotoInfraction(infraction, contenu, type, maintenant));
        photoRepository.save(photo);
        infraction.setAvecPhoto(true);
    }

    @Transactional(readOnly = true)
    public PhotoInfraction lire(Long infractionId) {
        return photoRepository.findByInfractionId(infractionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aucune photo pour cette infraction."));
    }

    /** Le type réel du fichier, d'après ses premiers octets (signature). */
    static String typeDe(byte[] c) {
        if (c.length >= 3 && (c[0] & 0xFF) == 0xFF && (c[1] & 0xFF) == 0xD8 && (c[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (c.length >= 8 && (c[0] & 0xFF) == 0x89 && c[1] == 'P' && c[2] == 'N' && c[3] == 'G') return "image/png";
        if (c.length >= 12 && c[0] == 'R' && c[1] == 'I' && c[2] == 'F' && c[3] == 'F'
                && c[8] == 'W' && c[9] == 'E' && c[10] == 'B' && c[11] == 'P') return "image/webp";
        return "inconnu";
    }
}
