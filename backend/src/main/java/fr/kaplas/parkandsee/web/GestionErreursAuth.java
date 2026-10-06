package fr.kaplas.parkandsee.web;

import fr.kaplas.parkandsee.service.AuthException;
import fr.kaplas.parkandsee.web.dto.ErreurAuthDto;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * US16 - Réponse aux erreurs de compte et de session, pour toutes les routes qui lisent le jeton
 * (/api/auth, et /api/paiements quand le conducteur est connecté) : le statut de l'erreur et { code, message }.
 */
@RestControllerAdvice
public class GestionErreursAuth {

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ErreurAuthDto> erreur(AuthException exception) {
        return ResponseEntity.status(exception.getStatut())
                .body(new ErreurAuthDto(exception.getCode(), exception.getMessage()));
    }
}
