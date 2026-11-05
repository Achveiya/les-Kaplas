package fr.kaplas.parkandsee.web.dto;

/** US15 - Corps de POST /api/auth/sso/echange : le code d'échange à usage unique reçu au retour du SSO. */
public record EchangeSsoRequete(String code) {
}
