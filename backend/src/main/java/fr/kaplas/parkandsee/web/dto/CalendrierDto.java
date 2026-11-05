package fr.kaplas.parkandsee.web.dto;

import fr.kaplas.parkandsee.domain.FournisseurCalendrier;

import java.time.LocalDateTime;

/**
 * SCRUM-77 - État de la connexion au calendrier professionnel.
 *
 * {@code adresseFlux} (chemin de l'abonnement, à compléter par l'origine du site) n'est rempli qu'à la réponse de la
 * connexion : le jeton n'est pas conservé en clair, il ne peut pas être redonné ensuite.
 */
public record CalendrierDto(boolean connecte, FournisseurCalendrier fournisseur, LocalDateTime connecteLe,
                            LocalDateTime derniereSynchroLe, String adresseFlux) {

    public static CalendrierDto deconnecte() {
        return new CalendrierDto(false, null, null, null, null);
    }
}
