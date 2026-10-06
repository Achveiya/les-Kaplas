import React from "react";
import { Link } from "react-router-dom";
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
  .cpt-champ small { font-size: 12.5px; color: ${theme.muted}; }
  .cpt-retour { padding: 12px 14px; border-radius: 12px; font-size: 13.5px; line-height: 1.45; }
  .cpt-retour--erreur { background: #FEF2F2; border: 1px solid #FECACA; color: #991B1B; }
  .cpt-retour--succes { background: ${theme.successBg}; color: ${theme.successText}; font-weight: 600; }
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
