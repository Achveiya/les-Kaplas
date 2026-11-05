package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * US15 - Règles du SSO sans serveur (SCRUM-74) : rôle d'un nouveau compte lu dans les claims, défi PKCE, configuration
 * complète ou non.
 */
class SsoServiceTest {

    @Test
    void leRoleDUnNouveauCompteVientDuClaimConfigure() {
        SsoService sso = service(proprietes("groups", "parking-gestion", "parking-agents"));

        assertThat(sso.role(jeton(Map.of("groups", List.of("tous", "parking-gestion"))))).isEqualTo(Role.GESTIONNAIRE);
        assertThat(sso.role(jeton(Map.of("groups", List.of("parking-agents"))))).isEqualTo(Role.AGENT);
        // Les deux : le rôle le plus large l'emporte.
        assertThat(sso.role(jeton(Map.of("groups", List.of("parking-agents", "parking-gestion"))))).isEqualTo(Role.GESTIONNAIRE);
        assertThat(sso.role(jeton(Map.of("groups", List.of("compta"))))).isEqualTo(Role.CONDUCTEUR);
        assertThat(sso.role(jeton(Map.of()))).isEqualTo(Role.CONDUCTEUR);
        // Une chaîne séparée par des espaces ou des virgules est aussi acceptée.
        assertThat(sso.role(jeton(Map.of("groups", "tous, parking-agents")))).isEqualTo(Role.AGENT);
    }

    @Test
    void leClaimDesRolesPeutEtreImbrique() {
        SsoService sso = service(proprietes("realm_access.roles", "gestionnaire", null));

        assertThat(sso.role(jeton(Map.of("realm_access", Map.of("roles", List.of("gestionnaire"))))))
                .isEqualTo(Role.GESTIONNAIRE);
        assertThat(sso.role(jeton(Map.of("realm_access", "pas-un-objet")))).isEqualTo(Role.CONDUCTEUR);
    }

    @Test
    void sansClaimDeRolesConfigureToutNouveauCompteEstConducteur() {
        SsoService sso = service(proprietes(null, "parking-gestion", null));

        assertThat(sso.role(jeton(Map.of("groups", List.of("parking-gestion"))))).isEqualTo(Role.CONDUCTEUR);
    }

    @Test
    void leDefiPkceEstCeluiDeLaRfc7636() {
        // Exemple de l'annexe B de la RFC 7636.
        assertThat(SsoService.defiPkce("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
                .isEqualTo("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");
    }

    @Test
    void leSsoNEstProposeQueSIlEstActiveEtConfigure() {
        assertThat(new ProprietesSso(true, "Pro", "https://idp", "app", "s", "https://retour", "http://web",
                "openid", null, null, null, true, Duration.ofSeconds(5)).estUtilisable()).isTrue();
        assertThat(new ProprietesSso(false, "Pro", "https://idp", "app", "s", "https://retour", "http://web",
                "openid", null, null, null, true, Duration.ofSeconds(5)).estUtilisable()).isFalse();
        assertThat(new ProprietesSso(true, "Pro", " ", "app", "s", "https://retour", "http://web",
                "openid", null, null, null, true, Duration.ofSeconds(5)).estUtilisable()).isFalse();
        assertThat(new ProprietesSso(true, "Pro", "https://idp", null, "s", "https://retour", "http://web",
                "openid", null, null, null, true, Duration.ofSeconds(5)).estUtilisable()).isFalse();
    }

    private static ProprietesSso proprietes(String claimRoles, String gestionnaire, String agent) {
        return new ProprietesSso(true, "Pro", "https://idp.exemple.fr", "park-and-see", "secret",
                "http://localhost:3000/api/auth/sso/retour", "http://localhost:3000", "openid profile email",
                claimRoles, gestionnaire, agent, true, Duration.ofSeconds(5));
    }

    private static SsoService service(ProprietesSso proprietes) {
        return new SsoService(proprietes, null, null, null);
    }

    private static Jwt jeton(Map<String, Object> claims) {
        Jwt.Builder jeton = Jwt.withTokenValue("jeton").header("alg", "RS256").subject("sujet");
        claims.forEach(jeton::claim);
        return jeton.build();
    }
}
