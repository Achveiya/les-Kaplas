package fr.kaplas.parkandsee.service;

import fr.kaplas.parkandsee.domain.Role;
import fr.kaplas.parkandsee.domain.SessionUtilisateur;
import fr.kaplas.parkandsee.domain.Utilisateur;
import fr.kaplas.parkandsee.repository.SessionUtilisateurRepository;
import fr.kaplas.parkandsee.repository.UtilisateurRepository;
import fr.kaplas.parkandsee.web.dto.ConnexionRequete;
import fr.kaplas.parkandsee.web.dto.InscriptionRequete;
import fr.kaplas.parkandsee.web.dto.MotDePasseRequete;
import fr.kaplas.parkandsee.web.dto.ProfilRequete;
import fr.kaplas.parkandsee.web.dto.SessionDto;
import fr.kaplas.parkandsee.web.dto.UtilisateurDto;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * US16 - Comptes et sessions : inscription, connexion, déconnexion, profil et mot de passe.
 * Les mots de passe sont hachés avec BCrypt ; ils ne sont jamais renvoyés, ni journalisés, ni recopiés
 * dans un message d'erreur.
 */
@Service
@Transactional
public class AuthService {

    public static final int MOT_DE_PASSE_MIN = 8;
    /** BCrypt ignore ce qui dépasse 72 octets : un mot de passe plus long est refusé plutôt que tronqué. */
    public static final int MOT_DE_PASSE_MAX = 72;
    static final int DUREE_SESSION_JOURS = 7;

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String PREFIXE_JETON = "Bearer ";
    private static final String IDENTIFIANTS_INCORRECTS = "E-mail ou mot de passe incorrect.";

    private final UtilisateurRepository utilisateurRepository;
    private final SessionUtilisateurRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom aleatoire = new SecureRandom();
    /** Hachage factice, comparé quand l'e-mail est inconnu : la réponse met le même temps que pour un vrai compte. */
    private final String hachageFactice;

    public AuthService(UtilisateurRepository utilisateurRepository, SessionUtilisateurRepository sessionRepository,
                       PasswordEncoder passwordEncoder) {
        this.utilisateurRepository = utilisateurRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.hachageFactice = passwordEncoder.encode("mot-de-passe-factice");
    }

    /** Crée le compte d'un conducteur et ouvre sa session. */
    public SessionDto inscrire(InscriptionRequete requete) {
        String prenom = texteObligatoire(requete.prenom(), "Le prénom");
        String nom = texteObligatoire(requete.nom(), "Le nom");
        String email = emailValide(requete.email());
        verifierMotDePasse(requete.motDePasse());
        if (utilisateurRepository.existsByEmailIgnoreCase(email)) {
            throw new AuthException(HttpStatus.CONFLICT, "EMAIL_DEJA_UTILISE", "Un compte existe déjà avec cet e-mail.");
        }
        Utilisateur utilisateur = utilisateurRepository.save(new Utilisateur(nom, prenom, email,
                passwordEncoder.encode(requete.motDePasse()), Role.CONDUCTEUR));
        return ouvrirSession(utilisateur);
    }

    /** Ouvre une session. La réponse est la même pour un e-mail inconnu et pour un mauvais mot de passe. */
    public SessionDto connecter(ConnexionRequete requete) {
        String email = requete.email() == null ? "" : requete.email().trim().toLowerCase(Locale.ROOT);
        String motDePasse = requete.motDePasse() == null ? "" : requete.motDePasse();
        Utilisateur utilisateur = utilisateurRepository.findByEmailIgnoreCase(email).orElse(null);
        String hachage = utilisateur != null && estBCrypt(utilisateur.getMotDePasseHash())
                ? utilisateur.getMotDePasseHash()
                : hachageFactice;
        boolean correct = passwordEncoder.matches(motDePasse, hachage);
        if (utilisateur == null || hachage == hachageFactice || !correct) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "IDENTIFIANTS_INCORRECTS", IDENTIFIANTS_INCORRECTS);
        }
        return ouvrirSession(utilisateur);
    }

    /** Ferme la session du jeton : il ne donne plus accès à rien. Sans effet si le jeton est déjà invalide. */
    public void deconnecter(String enTeteAuthorization) {
        String jeton = jetonDe(enTeteAuthorization);
        if (jeton != null) {
            sessionRepository.findByJetonHash(empreinte(jeton)).ifPresent(sessionRepository::delete);
        }
    }

    /** L'identifiant du compte de la session ; 401 sans jeton valide. */
    @Transactional(readOnly = true)
    public Long idUtilisateurConnecte(String enTeteAuthorization) {
        return sessionValide(enTeteAuthorization).getUtilisateur().getId();
    }

    /**
     * Pour les routes réservées à certains rôles (le contrôle par un agent) : 401 sans jeton valide,
     * 403 si le compte connecté n'a aucun des rôles attendus. Renvoie l'identifiant du compte (l'agent qui
     * verbalise, US13).
     */
    @Transactional(readOnly = true)
    public Long exigerRole(String enTeteAuthorization, Role... roles) {
        Utilisateur utilisateur = sessionValide(enTeteAuthorization).getUtilisateur();
        if (!Set.of(roles).contains(utilisateur.getRole())) {
            // US12 - Le suivi de l'occupation dans le temps est réservé aux gestionnaires.
            String message = Set.of(roles).equals(Set.of(Role.GESTIONNAIRE))
                    ? "Cet écran est réservé aux gestionnaires."
                    : "Cet écran est réservé aux agents de contrôle.";
            throw new AuthException(HttpStatus.FORBIDDEN, "ACCES_REFUSE", message);
        }
        return utilisateur.getId();
    }

    /**
     * Pour les routes ouvertes aussi sans compte (le paiement) : l'identifiant du compte si la requête porte un
     * jeton, null si elle n'en porte pas. Un jeton présent mais inconnu ou expiré est refusé (401) : le paiement
     * d'un conducteur qui se croit connecté n'est pas enregistré sans compte à son insu.
     */
    @Transactional(readOnly = true)
    public Long idUtilisateurSiConnecte(String enTeteAuthorization) {
        if (enTeteAuthorization == null || enTeteAuthorization.isBlank()) return null;
        return idUtilisateurConnecte(enTeteAuthorization);
    }

    @Transactional(readOnly = true)
    public UtilisateurDto profil(String enTeteAuthorization) {
        return UtilisateurDto.depuis(sessionValide(enTeteAuthorization).getUtilisateur());
    }

    public UtilisateurDto modifierProfil(String enTeteAuthorization, ProfilRequete requete) {
        Utilisateur utilisateur = sessionValide(enTeteAuthorization).getUtilisateur();
        String prenom = texteObligatoire(requete.prenom(), "Le prénom");
        String nom = texteObligatoire(requete.nom(), "Le nom");
        String email = emailValide(requete.email());
        boolean emailChange = !email.equalsIgnoreCase(utilisateur.getEmail());
        if (emailChange && utilisateurRepository.existsByEmailIgnoreCase(email)) {
            throw new AuthException(HttpStatus.CONFLICT, "EMAIL_DEJA_UTILISE", "Un compte existe déjà avec cet e-mail.");
        }
        utilisateur.setPrenom(prenom);
        utilisateur.setNom(nom);
        utilisateur.setEmail(email);
        return UtilisateurDto.depuis(utilisateur);
    }

    /**
     * Change le mot de passe si l'ancien est le bon, puis ferme les autres sessions du compte.
     *
     * US15 - Un compte créé par SSO n'a pas de mot de passe : il en définit un de secours sans ancien mot de passe (sa
     * session prouve déjà qui il est), pour se connecter de façon classique si le SSO est indisponible.
     */
    public void changerMotDePasse(String enTeteAuthorization, MotDePasseRequete requete) {
        SessionUtilisateur session = sessionValide(enTeteAuthorization);
        Utilisateur utilisateur = session.getUtilisateur();
        String ancien = requete.ancienMotDePasse() == null ? "" : requete.ancienMotDePasse();
        boolean premierMotDePasse = SsoService.SANS_MOT_DE_PASSE.equals(utilisateur.getMotDePasseHash());
        if (!premierMotDePasse && (!estBCrypt(utilisateur.getMotDePasseHash())
                || !passwordEncoder.matches(ancien, utilisateur.getMotDePasseHash()))) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "ANCIEN_MOT_DE_PASSE_INCORRECT",
                    "L'ancien mot de passe est incorrect.");
        }
        verifierMotDePasse(requete.nouveauMotDePasse());
        utilisateur.setMotDePasseHash(passwordEncoder.encode(requete.nouveauMotDePasse()));
        sessionRepository.findByUtilisateurId(utilisateur.getId()).stream()
                .filter(autre -> !autre.getId().equals(session.getId()))
                .forEach(sessionRepository::delete);
    }

    /**
     * Ouvre une session pour ce compte : après l'inscription, la connexion par mot de passe, ou la connexion SSO (US15,
     * {@link SsoService}) une fois le compte professionnel reconnu.
     */
    public SessionDto ouvrirSession(Utilisateur utilisateur) {
        byte[] octets = new byte[32];
        aleatoire.nextBytes(octets);
        String jeton = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
        LocalDateTime maintenant = LocalDateTime.now();
        LocalDateTime expireLe = maintenant.plusDays(DUREE_SESSION_JOURS);
        sessionRepository.save(new SessionUtilisateur(empreinte(jeton), utilisateur, maintenant, expireLe));
        return new SessionDto(jeton, expireLe.truncatedTo(ChronoUnit.SECONDS), UtilisateurDto.depuis(utilisateur));
    }

    /** La session du jeton reçu dans l'en-tête "Authorization: Bearer ..." ; 401 s'il manque, est inconnu ou expiré. */
    private SessionUtilisateur sessionValide(String enTeteAuthorization) {
        String jeton = jetonDe(enTeteAuthorization);
        SessionUtilisateur session = jeton == null ? null : sessionRepository.findByJetonHash(empreinte(jeton)).orElse(null);
        if (session == null || !session.getExpireLe().isAfter(LocalDateTime.now())) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "NON_AUTHENTIFIE", "Connectez-vous pour accéder à votre compte.");
        }
        return session;
    }

    private static String jetonDe(String enTeteAuthorization) {
        if (enTeteAuthorization == null || !enTeteAuthorization.startsWith(PREFIXE_JETON)) return null;
        String jeton = enTeteAuthorization.substring(PREFIXE_JETON.length()).trim();
        return jeton.isEmpty() ? null : jeton;
    }

    private static String empreinte(String jeton) {
        try {
            byte[] hachage = MessageDigest.getInstance("SHA-256").digest(jeton.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hachage);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Vrai pour un hachage BCrypt ; faux pour les comptes créés avant l'authentification, qui ne peuvent pas se connecter. */
    private static boolean estBCrypt(String hachage) {
        return hachage != null && hachage.startsWith("$2");
    }

    private static String texteObligatoire(String valeur, String libelle) {
        String texte = valeur == null ? "" : valeur.trim();
        if (texte.isEmpty() || texte.length() > 100) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "CHAMP_INVALIDE",
                    libelle + " est obligatoire (100 caractères au plus).");
        }
        return texte;
    }

    private static String emailValide(String valeur) {
        String email = valeur == null ? "" : valeur.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "EMAIL_INVALIDE", "L'adresse e-mail n'est pas valide.");
        }
        return email;
    }

    private static void verifierMotDePasse(String motDePasse) {
        int longueur = motDePasse == null ? 0 : motDePasse.getBytes(StandardCharsets.UTF_8).length;
        if (longueur < MOT_DE_PASSE_MIN || longueur > MOT_DE_PASSE_MAX) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "MOT_DE_PASSE_INVALIDE",
                    "Le mot de passe doit contenir entre " + MOT_DE_PASSE_MIN + " et " + MOT_DE_PASSE_MAX + " caractères.");
        }
    }
}
