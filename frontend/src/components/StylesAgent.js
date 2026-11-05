import { theme } from "../theme";

/**
 * Styles sobres des écrans de l'agent et du gestionnaire : fond blanc, listes séparées par des filets plutôt que des
 * cartes, une seule couleur d'accent, du rouge seulement pour les infractions.
 */
export const COULEURS_AGENT = {
  rouge: "#B91C1C",
  rougeFond: "#FEF2F2",
  vert: "#15803D",
  vertFond: "#F0FDF4",
  orange: "#C2410C",
  orangeFond: "#FFF7ED",
  filet: "#E5E7EB",
};

const C = COULEURS_AGENT;

export const STYLES_AGENT = `
  .sta-fond:has(.ag) { background: #FFFFFF; }
  .ag { display: flex; flex-direction: column; gap: 0; }
  .ag-section { margin-top: 36px; }
  .ag h2 {
    margin: 0 0 12px; font-size: 13px; font-weight: 600; letter-spacing: 0.06em; text-transform: uppercase; color: ${theme.muted};
  }
  .ag-grille { display: grid; grid-template-columns: 1fr; gap: 32px; margin-top: 28px; }
  @media (min-width: 900px) { .ag-grille { grid-template-columns: 1fr 1fr; gap: 48px; } }

  .ag-plaque { display: flex; gap: 8px; }
  .ag-plaque input {
    flex: 1; min-width: 0; padding: 14px; border: 1.5px solid ${theme.ink}; border-radius: 8px; background: #FFFFFF; color: ${theme.ink};
    font: 600 20px/1 ui-monospace, SFMono-Regular, Menlo, monospace; letter-spacing: 0.08em; text-transform: uppercase;
  }
  .ag-plaque input[aria-invalid="true"] { border-color: ${C.rouge}; }
  .ag-plaque input:focus-visible, .ag-bouton:focus-visible, .ag-lien:focus-visible, .ag-ligne-parking:focus-visible { outline: 2px solid ${theme.accent}; outline-offset: 2px; }
  .ag-bouton { box-sizing: border-box;
    display: inline-flex; align-items: center; justify-content: center; padding: 0 22px; min-height: 48px; border: 0; border-radius: 8px;
    background: ${theme.ink}; color: #FFFFFF; font: 600 15px inherit; font-family: inherit; text-decoration: none; cursor: pointer;
  }
  .ag-bouton--bloc { display: flex; width: 100%; margin-top: 24px; }
  .ag-bouton--contour { background: #FFFFFF; border: 1.5px solid ${C.rouge}; color: ${C.rouge}; }
  .ag-bouton--petit { min-height: 34px; padding: 0 12px; background: #FFFFFF; border: 1px solid ${C.filet}; color: ${theme.ink}; font-weight: 500; font-size: 14px; }
  .ag-lien { padding: 0; border: 0; background: none; color: ${theme.muted}; font: inherit; font-size: 14px; text-decoration: none; cursor: pointer; }
  .ag-lien:hover { color: ${theme.ink}; }
  .ag-erreur { margin: 8px 0 0; color: ${C.rouge}; font-size: 14px; }
  .ag-jour { margin: 16px 0 0; color: ${theme.muted}; font-size: 14px; }
  .ag-jour b { color: ${theme.ink}; }
  .ag-alerte { margin: 8px 0 0; font-size: 14px; color: ${C.orange}; }

  .ag-titre-badge { display: flex; align-items: baseline; gap: 8px; }
  .ag-badge { padding: 1px 8px; border-radius: 999px; background: ${C.rouge}; color: #FFFFFF; font-size: 12px; font-weight: 600; }
  .ag-liste { list-style: none; margin: 0; padding: 0; }
  .ag-liste > li { border-bottom: 1px solid ${C.filet}; }
  .ag-vehicule { display: grid; grid-template-columns: 1fr auto auto; align-items: center; gap: 12px; padding: 12px 0; }
  .ag-immat { font: 600 14px ui-monospace, SFMono-Regular, Menlo, monospace; border: 1px solid ${theme.ink}; border-radius: 4px; padding: 2px 6px; }
  .ag-vehicule small { display: block; margin-top: 4px; color: ${theme.muted}; font-size: 13px; }
  .ag-retard { color: ${C.rouge}; font-size: 13px; white-space: nowrap; font-variant-numeric: tabular-nums; }
  .ag-vide { margin: 0; padding: 12px 0; color: ${theme.muted}; font-size: 14px; border-bottom: 1px solid ${C.filet}; }

  .ag-ligne-parking {
    display: grid; grid-template-columns: 1fr auto 44px; gap: 12px; align-items: center; width: 100%; padding: 12px 0 6px;
    border: 0; background: none; color: inherit; font: inherit; text-align: left; cursor: pointer;
  }
  .ag-ligne-parking span:first-child { font-weight: 500; }
  .ag-libres { color: ${theme.muted}; font-size: 14px; font-variant-numeric: tabular-nums; }
  .ag-pct { text-align: right; font-variant-numeric: tabular-nums; }
  .ag-barre { height: 3px; margin-bottom: 12px; border-radius: 2px; background: ${C.filet}; }
  .ag-barre i { display: block; height: 100%; border-radius: 2px; background: ${theme.accent}; }
  .ag-zones { padding: 0 0 12px 12px; color: ${theme.muted}; font-size: 14px; }
  .ag-zones div { display: flex; justify-content: space-between; padding: 3px 0; }

  /* Résultat de contrôle */
  .ag-resultat { max-width: 440px; width: 100%; margin: 8px auto 0; }
  .ag-resultat-tete { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-top: 16px; }
  .ag-resultat-tete .ag-immat { font-size: 22px; letter-spacing: 0.06em; border-width: 1.5px; border-radius: 6px; padding: 4px 10px; }
  .ag-etiquette { padding: 3px 10px; border-radius: 999px; font-size: 13px; font-weight: 600; white-space: nowrap; }
  .ag-etiquette--ko { background: ${C.rougeFond}; color: ${C.rouge}; }
  .ag-etiquette--leger { background: ${C.orangeFond}; color: ${C.orange}; }
  .ag-etiquette--ok { background: ${C.vertFond}; color: ${C.vert}; }
  .ag-etiquette--neutre { background: #F3F4F6; color: ${theme.muted}; }
  .ag-grand { margin: 28px 0 2px; font-size: 40px; font-weight: 600; font-variant-numeric: tabular-nums; }
  .ag-sous { margin: 0 0 24px; color: ${theme.muted}; }
  .ag-details { margin: 0; border-top: 1px solid ${C.filet}; }
  .ag-details div { display: flex; justify-content: space-between; gap: 12px; padding: 11px 0; border-bottom: 1px solid ${C.filet}; font-size: 14px; }
  .ag-details dt { color: ${theme.muted}; }
  .ag-details dd { margin: 0; font-weight: 500; text-align: right; }
`;
