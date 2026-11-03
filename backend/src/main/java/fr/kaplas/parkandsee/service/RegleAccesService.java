/**
 * Service métier : Vérification des règles d'accès par zone
 * User Story : US14 – Règles de contrôle d'accès par zone (SCRUM-71)
 * 
 * Ce service valide les conditions d'accès à une zone lors d'une tentative de réservation.
 * Il vérifie successivement les restrictions appliquées à la zone :
 * 1. La conformité du type de véhicule (ex: réservé MOTO).
 * 2. Le respect de la plage horaire d'accès autorisée.
 * 3. L'appartenance de l'utilisateur (e-mail) ou du véhicule (immatriculation) à la liste blanche dérogatoire.
 * 
 * En cas de non-respect d'une règle, une `ReservationException` est levée avec un message métier explicite.
 */
package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.RegleAcces;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.domain.Vehicule;
import fr.kaplas.parkandsee.domain.Zone;
import fr.kaplas.parkandsee.repository.RegleAccesRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.util.List;

@Service
public class RegleAccesService {

    @Autowired
    private RegleAccesRepository regleAccesRepository;

    public void verifierAccesZone(Zone zone, Utilisateur utilisateur, Vehicule vehicule) {
        List<RegleAcces> regles = regleAccesRepository.findByZoneIdAndActiveTrue(zone.getId());
        LocalTime maintenant = LocalTime.now();

        for (RegleAcces regle : regles) {
            // 1. Restriction par type de véhicule
            if (regle.getTypeVehiculeAutorise() != null && !regle.getTypeVehiculeAutorise().equals(vehicule.getType())) {
                throw new ReservationException(HttpStatus.BAD_REQUEST, "ACCES_REFUSE",
                        "La zone " + zone.getCode() + " est réservée aux véhicules de type " + regle.getTypeVehiculeAutorise());
            }

            // 2. Restriction par créneau horaire
            if (regle.getHeureDebut() != null && regle.getHeureFin() != null) {
                if (maintenant.isBefore(regle.getHeureDebut()) || maintenant.isAfter(regle.getHeureFin())) {
                    throw new ReservationException(HttpStatus.BAD_REQUEST, "ACCES_REFUSE",
                            "La zone " + zone.getCode() + " n'est pas accessible à cette heure-ci.");
                }
            }

            // 3. Restriction par liste blanche
            if (regle.getListeBlanche() != null && !regle.getListeBlanche().isEmpty()) {
                boolean autorise = regle.getListeBlanche().contains(utilisateur.getEmail())
                        || (vehicule != null && regle.getListeBlanche().contains(vehicule.getImmatriculation()));
                if (!autorise) {
                    throw new ReservationException(HttpStatus.FORBIDDEN, "ACCES_REFUSE",
                            "Vous n'êtes pas autorisé à accéder à la zone " + zone.getCode());
                }
            }
        }
    }
}