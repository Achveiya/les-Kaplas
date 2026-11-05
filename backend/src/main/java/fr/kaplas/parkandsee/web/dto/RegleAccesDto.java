package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.TypeVehicule;
import java.time.LocalTime;
import java.util.List;

public record RegleAccesDto(
        Long id,
        Long zoneId,
        TypeVehicule typeVehiculeAutorise,
        LocalTime heureDebut,
        LocalTime heureFin,
        List<String> listeBlanche,
        boolean active
) {}