import React, { useState } from "react";
import { Link, useLocation } from "react-router-dom";
import { useSession } from "../session";
import { theme } from "../theme";

/**
 * Éléments communs aux écrans du compte (US16) : connexion, inscription et « Mon compte ».
 */

/** Initiales du conducteur, pour sa pastille : "Camille Martin" -> "CM". */
export function initiales(utilisateur) {
  return `${utilisateur.prenom?.[0] ?? ""}${utilisateur.nom?.[0] ?? ""}`.toUpperCase();
}

/**
 * Accès au compte : la pastille aux initiales du conducteur connecté (vers « Mon compte »),
 * ou un bouton « Se connecter ». `ombre` : posé par-dessus la carte, sur téléphone.
 */
export function BoutonCompte({ ombre }) {
  const session = useSession();
  const relief = ombre ? { boxShadow: "0 2px 8px rgba(18,21,28,0.16)" } : {};

  if (!session) {
    return (
      <Link to="/connexion" style={{ ...styles.connexion, ...relief, border: ombre ? "none" : `1px solid ${theme.borderStrong}` }}>
        Se connecter
      </Link>
    );
  }
  const { utilisateur } = session;
  return (
    <Link
      to="/mon-compte"
      aria-label={`Mon compte : ${utilisateur.prenom} ${utilisateur.nom}`}
      title="Mon compte"
      style={{ ...styles.pastille, ...relief }}
    >
      {initiales(utilisateur)}
    </Link>
  );
}

/** Champ de formulaire avec son libellé et, au besoin, une ligne d'aide sous le champ. */
export function Champ({ id, libelle, aide, ...champ }) {
  return (
    <div className="cpt-champ">
      <label htmlFor={id}>{libelle}</label>
      <input id={id} aria-describedby={aide ? `${id}-aide` : undefined} {...champ} />
      {aide && <small id={`${id}-aide`}>{aide}</small>}
    </div>
  );
}

/** Champ de mot de passe, avec un bouton pour afficher ou masquer ce qui est saisi. */
export function ChampMotDePasse({ id, libelle, aide, ...champ }) {
  const [visible, setVisible] = useState(false);
  return (
    <div className="cpt-champ">
      <label htmlFor={id}>{libelle}</label>
      <div className="cpt-secret">
        <input id={id} type={visible ? "text" : "password"} aria-describedby={aide ? `${id}-aide` : undefined} {...champ} />
        <button type="button" onClick={() => setVisible((v) => !v)} aria-pressed={visible} aria-controls={id}>
          {visible ? "Masquer" : "Afficher"}
          <span className="cpt-hors-ecran"> le mot de passe</span>
        </button>
      </div>
      {aide && <small id={`${id}-aide`}>{aide}</small>}
    </div>
  );
}

/**
 * L'écran où revenir après la connexion ou l'inscription (par exemple le paiement en cours), transmis par
 * `state.retour` ; la carte par défaut. Seule une adresse interne est acceptée.
 */
export function useRetourApresConnexion() {
  const retour = useLocation().state?.retour;
  return typeof retour === "string" && retour.startsWith("/") && !retour.startsWith("//") ? retour : "/";
}

/** Message de retour d'un formulaire : une erreur (annoncée tout de suite) ou une confirmation. */
export function Retour({ erreur, succes }) {
  if (!erreur && !succes) return null;
  return (
    <div role={erreur ? "alert" : "status"} className={erreur ? "cpt-retour cpt-retour--erreur" : "cpt-retour cpt-retour--succes"}>
      {erreur ?? succes}
    </div>
  );
}

const styles = {
  pastille: {
    width: 44,
    height: 44,
    borderRadius: "50%",
    flexShrink: 0,
    display: "flex",
    alignItems: "center",
    justifyContent: "center",
    background: theme.accent,
    color: "#FFFFFF",
    fontSize: 15,
    fontWeight: 800,
    textDecoration: "none",
  },
  connexion: {
    minHeight: 44,
    boxSizing: "border-box",
    padding: "0 16px",
    borderRadius: 999,
    flexShrink: 0,
    display: "flex",
    alignItems: "center",
    background: theme.surface,
    color: theme.ink,
    fontSize: 13.5,
    fontWeight: 700,
    textDecoration: "none",
  },
};

/** Styles des formulaires du compte : les champs, le focus clavier et les messages ne s'écrivent pas en styles en ligne. */
export const STYLES_COMPTE = `
  .cpt-formulaire { display: flex; flex-direction: column; gap: 16px; }
  .cpt-champ { display: flex; flex-direction: column; gap: 6px; }
  .cpt-champ label { font-size: 13.5px; font-weight: 700; color: ${theme.ink}; }
  .cpt-champ input {
    min-height: 50px; padding: 0 16px; box-sizing: border-box; border-radius: 12px;
    border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink};
    font-size: 15px; font-family: inherit;
  }
  .cpt-champ input::placeholder { color: ${theme.mutedLight}; }
  .cpt-champ input:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .cpt-secret { position: relative; display: flex; }
  .cpt-secret input { flex: 1; min-width: 0; padding-right: 96px; }
  .cpt-secret button {
    position: absolute; top: 50%; right: 6px; transform: translateY(-50%); cursor: pointer;
    min-height: 38px; padding: 0 12px; border: none; border-radius: 8px; background: transparent;
    color: ${theme.accent}; font: 700 13px inherit; font-family: inherit;
  }
  .cpt-secret button:hover { background: ${theme.bg}; }
  .cpt-secret button:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 1px; }
  .cpt-hors-ecran { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
  .cpt-champ small { font-size: 12.5px; color: ${theme.muted}; }
  .cpt-retour { padding: 12px 14px; border-radius: 12px; font-size: 13.5px; line-height: 1.45; }
  .cpt-aide-secours { margin: 0; font-size: 14px; line-height: 1.5; color: ${theme.muted}; }
  .cpt-retour--erreur { background: #FEF2F2; border: 1px solid #FECACA; color: #991B1B; }
  .cpt-retour--succes { background: ${theme.successBg}; color: ${theme.successText}; font-weight: 600; }
  .cpt-paiements { margin: 0; padding: 0; list-style: none; display: flex; flex-direction: column; }
  .cpt-paiements li + li { border-top: 1px solid ${theme.border}; }
  .cpt-paiements a { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 0; color: ${theme.ink}; text-decoration: none; }
  .cpt-paiements a:hover strong:first-child { text-decoration: underline; }
  .cpt-paiements a:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; border-radius: 6px; }
  .cpt-paiements span { min-width: 0; display: flex; flex-direction: column; gap: 2px; }
  .cpt-paiements strong { font-size: 14.5px; font-weight: 700; overflow-wrap: anywhere; }
  .cpt-paiements small { font-size: 12.5px; color: ${theme.muted}; }
  .cpt-paiements .cpt-montant { flex-shrink: 0; font-size: 15px; font-weight: 800; font-variant-numeric: tabular-nums; }
  .cpt-lien { color: ${theme.accent}; font-weight: 700; text-decoration: none; }
  .cpt-lien:hover { text-decoration: underline; }
  .cpt-lien:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; border-radius: 4px; }

  /* Écrans de connexion et d'inscription : une colonne centrée, la marque en tête. */
  .cpt-page { min-height: 100dvh; box-sizing: border-box; display: flex; flex-direction: column; background: ${theme.surface}; font-family: -apple-system, Segoe UI, Roboto, Arial, sans-serif; color: ${theme.ink}; }
  .cpt-colonne { width: 100%; max-width: 400px; margin: 0 auto; padding: 48px 24px 24px; box-sizing: border-box; flex: 1; display: flex; flex-direction: column; gap: 20px; }
  .cpt-marque { display: flex; flex-direction: column; align-items: center; gap: 12px; text-align: center; margin-bottom: 8px; }
  .cpt-logo {
    width: 64px; height: 64px; border-radius: 16px; display: flex; align-items: center; justify-content: center;
    background: ${theme.accent}; color: #FFFFFF; font-size: 32px; font-weight: 800;
  }
  .cpt-marque h1 { margin: 0; font-size: 22px; font-weight: 800; letter-spacing: 0.02em; }
  .cpt-marque h1 small { display: block; margin-top: 4px; font-size: 13px; font-weight: 600; letter-spacing: 0; color: ${theme.muted}; }
  .cpt-marque p { margin: 0; font-size: 14px; line-height: 1.45; color: ${theme.muted}; }
  .cpt-separateur { display: flex; align-items: center; gap: 12px; font-size: 12.5px; color: ${theme.mutedLight}; }
  .cpt-separateur::before, .cpt-separateur::after { content: ""; flex: 1; border-top: 1px solid ${theme.border}; }
  .cpt-pied { margin: auto 0 0; padding-top: 16px; text-align: center; font-size: 14px; color: ${theme.muted}; }
  .cpt-demo { border-radius: 12px; border: 1px dashed ${theme.borderStrong}; color: ${theme.muted}; font-size: 12.5px; line-height: 1.45; }
  .cpt-demo summary { cursor: pointer; padding: 12px 14px; font-size: 13px; font-weight: 700; color: ${theme.ink}; border-radius: 12px; }
  .cpt-demo summary:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .cpt-demo > div { display: flex; align-items: center; flex-wrap: wrap; gap: 6px 12px; padding: 0 14px 14px; }
  .cpt-demo code { font: 600 12.5px ui-monospace, SFMono-Regular, Menlo, monospace; color: ${theme.ink}; }
  .cpt-demo button {
    margin-left: auto; cursor: pointer; padding: 6px 12px; border-radius: 8px; border: 1px solid ${theme.borderStrong};
    background: ${theme.surface}; color: ${theme.ink}; font: 700 12.5px inherit; font-family: inherit;
  }
  @media (min-width: 900px) {
    .cpt-page { background: ${theme.bg}; justify-content: center; padding: 32px 16px; }
    .cpt-colonne { flex: none; max-width: 440px; padding: 40px; background: ${theme.surface}; border: 1px solid ${theme.border}; border-radius: 20px; box-shadow: 0 8px 24px rgba(18, 21, 28, 0.06); }
    .cpt-pied { margin-top: 8px; }
  }
`;
