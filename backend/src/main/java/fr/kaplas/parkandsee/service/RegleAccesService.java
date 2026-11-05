/**
 * Service métier : Vérification des règles d'accès par zone
 * User Story : US14 – Règles de contrôle d'accès par zone (SCRUM-71)
 *
 * Ce service valide les conditions d'accès à une zone lors d'une tentative de réservation.
 * Pour chaque règle active de la zone :
 * 1. Un utilisateur (e-mail) ou un véhicule (immatriculation) inscrit sur la liste blanche de la règle n'est pas
 *    concerné par cette règle (dérogation).
 * 2. Sinon, le type de véhicule doit correspondre à celui de la règle (ex : réservé MOTO).
 * 3. Le début du créneau réservé doit tomber dans la plage horaire de la règle. Une plage peut passer minuit
 *    (ex : 22:00 - 06:00).
 * 4. Une règle qui ne porte qu'une liste blanche réserve la zone aux seuls inscrits.
 *
 * En cas de non-respect d'une règle, une `ReservationException` est levée avec un message métier explicite.
 */
package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.RegleAcces;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.RegleAccesRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Service
public class RegleAccesService {

    private final RegleAccesRepository regleAccesRepository;

    public RegleAccesService(RegleAccesRepository regleAccesRepository) {
        this.regleAccesRepository = regleAccesRepository;
    }

    /**
     * Vérifie que l'utilisateur peut réserver dans la zone avec ce véhicule, pour un créneau qui commence à
     * {@code debut} (et non à l'heure de la demande : on peut réserver le matin pour l'après-midi).
     */
    public void verifierAccesZone(Zone zone, Utilisateur utilisateur, Vehicule vehicule, LocalDateTime debut) {
        List<RegleAcces> regles = regleAccesRepository.findByZoneIdAndActiveTrue(zone.getId());
        LocalTime heure = debut.toLocalTime();

        for (RegleAcces regle : regles) {
            // 1. Dérogation : la règle ne s'applique pas aux personnes et véhicules de sa liste blanche
            if (estSurListeBlanche(regle, utilisateur, vehicule)) {
                continue;
            }

            // 2. Restriction par type de véhicule
            if (regle.getTypeVehiculeAutorise() != null
                    && (vehicule == null || regle.getTypeVehiculeAutorise() != vehicule.getType())) {
                throw new ReservationException(HttpStatus.BAD_REQUEST, "ACCES_REFUSE",
                        "La zone " + zone.getCode() + " est réservée aux véhicules de type " + regle.getTypeVehiculeAutorise() + ".");
            }

            // 3. Restriction par créneau horaire
            if (!dansLaPlage(heure, regle.getHeureDebut(), regle.getHeureFin())) {
                throw new ReservationException(HttpStatus.BAD_REQUEST, "ACCES_REFUSE",
                        "La zone " + zone.getCode() + " n'est pas accessible à cette heure-ci.");
            }

            // 4. Règle « liste blanche seule » : la zone est réservée aux inscrits
            boolean listeBlancheSeule = regle.getTypeVehiculeAutorise() == null
                    && regle.getHeureDebut() == null && regle.getHeureFin() == null
                    && regle.getListeBlanche() != null && !regle.getListeBlanche().isEmpty();
            if (listeBlancheSeule) {
                throw new ReservationException(HttpStatus.FORBIDDEN, "ACCES_REFUSE",
                        "Vous n'êtes pas autorisé à accéder à la zone " + zone.getCode() + ".");
            }
        }
    }

    private static boolean estSurListeBlanche(RegleAcces regle, Utilisateur utilisateur, Vehicule vehicule) {
        List<String> liste = regle.getListeBlanche();
        if (liste == null || liste.isEmpty()) {
            return false;
        }
        return liste.stream().anyMatch(identifiant ->
                (utilisateur != null && identifiant.equalsIgnoreCase(utilisateur.getEmail()))
                        || (vehicule != null && identifiant.equalsIgnoreCase(vehicule.getImmatriculation())));
    }

    /** Début inclus, fin exclue ; une borne absente ne limite pas ; une plage dont la fin précède le début passe minuit. */
    static boolean dansLaPlage(LocalTime heure, LocalTime debut, LocalTime fin) {
        if (debut == null && fin == null) {
            return true;
        }
        if (debut == null) {
            return heure.isBefore(fin);
        }
        if (fin == null) {
            return !heure.isBefore(debut);
        }
        if (!fin.isBefore(debut)) {
            return !heure.isBefore(debut) && heure.isBefore(fin);
        }
        return !heure.isBefore(debut) || heure.isBefore(fin);
    }
}
