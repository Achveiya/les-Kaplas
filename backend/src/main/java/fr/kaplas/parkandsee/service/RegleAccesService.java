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
            // 1. Dérogation prioritaire : Liste blanche
            boolean estEnListeBlanche = false;
            if (regle.getListeBlanche() != null && !regle.getListeBlanche().isEmpty()) {
                boolean matchEmail = utilisateur != null && regle.getListeBlanche().contains(utilisateur.getEmail());
                boolean matchPlaque = vehicule != null && regle.getListeBlanche().contains(vehicule.getImmatriculation());
                estEnListeBlanche = matchEmail || matchPlaque;
            }

            if (estEnListeBlanche) {
                continue;
            }

            // 2. Restriction par type de véhicule
            if (regle.getTypeVehiculeAutorise() != null && (vehicule == null || !regle.getTypeVehiculeAutorise().equals(vehicule.getType()))) {
                throw new ReservationException(HttpStatus.BAD_REQUEST, "ACCES_REFUSE",
                        "La zone " + zone.getCode() + " est réservée aux véhicules de type " + regle.getTypeVehiculeAutorise());
            }

            // 3. Restriction par créneau horaire
            if (regle.getHeureDebut() != null && regle.getHeureFin() != null) {
                if (maintenant.isBefore(regle.getHeureDebut()) || maintenant.isAfter(regle.getHeureFin())) {
                    throw new ReservationException(HttpStatus.BAD_REQUEST, "ACCES_REFUSE",
                            "La zone " + zone.getCode() + " n'est pas accessible à cette heure-ci.");
                }
            }
        }
    }
}