package fr.kaplas.parkandsee.web.dto;

/** Corps des réponses 402 (paiement refusé) et 503 (erreur technique) de POST /api/paiements. */
public record ErreurPaiementDto(String code, String message) {
}
