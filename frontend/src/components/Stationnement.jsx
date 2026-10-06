import React from "react";
import { Link } from "react-router-dom";
import { theme } from "../theme";

/**
 * Éléments communs aux écrans de paiement (US2), de suivi du stationnement (US4) et de prolongation (US17) :
 * mise en page, en-tête, styles et formats d'heure / de prix.
 */

/** Tant que la connexion (US16) n'existe pas, les écrans suivent le stationnement du jeu de données de test. */
const STATIONNEMENT_PAR_DEFAUT = 1;

/** Identifiant du stationnement suivi, lu dans l'URL : ?stationnementId=12 */
export function lireStationnementId(parametres) {
  return parametres.get("stationnementId") ?? STATIONNEMENT_PAR_DEFAUT;
}

const formatHeureFr = new Intl.DateTimeFormat("fr-FR", { hour: "2-digit", minute: "2-digit" });
const formatEurosFr = new Intl.NumberFormat("fr-FR", { style: "currency", currency: "EUR" });

/** "18:45" */
export function formatHeure(date) {
  return formatHeureFr.format(new Date(date));
}

/** "1,20 €" */
export function formatEuros(montant) {
  return formatEurosFr.format(montant);
}

/**
 * Colonne centrée, avec la place de la barre d'action fixée en bas sur téléphone.
 * `large` : sur ordinateur, la page s'élargit pour un contenu sur deux colonnes (écran de paiement).
 */
export function EcranStationnement({ children, large }) {
  return (
    <div className="sta-fond">
      <style>{STYLES_STATIONNEMENT}</style>
      <div className={large ? "sta-page sta-page--large" : "sta-page"}>{children}</div>
    </div>
  );
}

export function EnTeteEcran({ titre, retour, libelleRetour }) {
  return (
    <header className="sta-entete">
      <Link to={retour} aria-label={libelleRetour} className="sta-retour">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke={theme.ink} strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <polyline points="15 18 9 12 15 6" />
        </svg>
      </Link>
      <h1>{titre}</h1>
    </header>
  );
}

/** Action principale : fixée en bas de l'écran sur téléphone, à la suite du contenu sur ordinateur. */
export function BarreAction({ children }) {
  return (
    <div className="sta-barre">
      <div className="sta-barre-contenu">{children}</div>
    </div>
  );
}

const POLICE = "-apple-system, Segoe UI, Roboto, Arial, sans-serif";

/** Les survols, le focus clavier, les animations et les tailles selon l'écran ne s'écrivent pas en styles en ligne. */
export const STYLES_STATIONNEMENT = `
  .sta-fond { min-height: 100dvh; background: ${theme.bg}; font-family: ${POLICE}; color: ${theme.ink}; }
  .sta-page { max-width: 480px; margin: 0 auto; padding: 16px 16px 132px; box-sizing: border-box; display: flex; flex-direction: column; gap: 14px; }
  .sta-entete { display: flex; align-items: center; gap: 12px; margin-bottom: 2px; }
  .sta-entete h1 { margin: 0; font-size: 18px; font-weight: 800; }
  .sta-retour {
    width: 44px; height: 44px; border-radius: 12px; flex-shrink: 0;
    display: flex; align-items: center; justify-content: center;
    background: ${theme.surface}; border: 1px solid ${theme.border};
    transition: background 0.15s ease, border-color 0.15s ease;
  }
  .sta-retour:hover { background: ${theme.chip}; border-color: ${theme.borderStrong}; }

  .sta-carte {
    display: flex; flex-direction: column; gap: 14px; padding: 18px;
    background: ${theme.surface}; border: 1px solid ${theme.border}; border-radius: 16px;
    box-shadow: 0 2px 8px rgba(18, 21, 28, 0.04);
  }
  .sta-ligne { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; font-size: 13.5px; color: ${theme.muted}; }
  .sta-ligne strong { font-size: 14.5px; font-weight: 700; color: ${theme.ink}; text-align: right; }
  .sta-ligne + .sta-ligne { padding-top: 12px; border-top: 1px solid ${theme.border}; }
  /* Liste de lignes regroupées dans un même bloc (récapitulatif, reçu). */
  .sta-lignes { display: flex; flex-direction: column; gap: 12px; }

  .sta-bouton {
    display: block; width: 100%; box-sizing: border-box; cursor: pointer; text-align: center;
    padding: 16px; border-radius: 12px; border: 1px solid ${theme.accent};
    background: ${theme.accent}; color: #FFFFFF; font: 700 15px ${POLICE}; text-decoration: none;
    transition: filter 0.15s ease, opacity 0.15s ease;
  }
  .sta-bouton:disabled { opacity: 0.6; cursor: progress; }
  .sta-bouton--secondaire { background: ${theme.surface}; color: ${theme.ink}; border-color: ${theme.borderStrong}; }
  .sta-bouton--compact { width: auto; padding: 10px 16px; font-size: 13.5px; border-radius: 10px; }
  @media (hover: hover) {
    .sta-bouton:not(:disabled):hover { filter: brightness(0.94); }
  }
  .sta-bouton:focus-visible, .sta-retour:focus-visible, .sta-choix:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }

  .sta-barre {
    position: fixed; left: 0; right: 0; bottom: 0; z-index: 5;
    padding: 12px 16px calc(14px + env(safe-area-inset-bottom, 0px));
    background: ${theme.surface}; border-top: 1px solid ${theme.border};
    box-shadow: 0 -8px 24px rgba(18, 21, 28, 0.08);
  }
  .sta-barre-contenu { max-width: 448px; margin: 0 auto; display: flex; flex-direction: column; gap: 8px; }
  .sta-note { margin: 0; font-size: 12px; color: ${theme.muted}; text-align: center; }

  .sta-apparition { animation: sta-apparition 0.2s ease-out; }
  @keyframes sta-apparition { from { opacity: 0; transform: translateY(-4px); } to { opacity: 1; transform: none; } }
  .sta-squelette { border-radius: 10px; background: ${theme.chip}; animation: sta-squelette 1.2s ease-in-out infinite; }
  @keyframes sta-squelette { 50% { opacity: 0.45; } }

  /* Ordinateur : la colonne est présentée comme une fiche centrée, le bouton suit le contenu. */
  @media (min-width: 900px) {
    .sta-page { padding: 40px 16px 48px; gap: 16px; }
    .sta-page--large { max-width: 1296px; padding-left: 32px; padding-right: 32px; }
    .sta-entete h1 { font-size: 22px; }
    .sta-barre { position: static; padding: 0; background: none; border: none; box-shadow: none; }
    .sta-barre-contenu { max-width: none; }
  }
  @media (prefers-reduced-motion: reduce) {
    .sta-apparition, .sta-squelette { animation: none; }
  }
`;
