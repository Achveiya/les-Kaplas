import React from "react";
import { Link } from "react-router-dom";
import { theme } from "../theme";

/** Adresses des écrans de l'agent : contrôle (US10), verbalisation (US13), historique (US14). */
export const ADRESSE_HISTORIQUE = "/controle-historique";
export const ADRESSE_VERBALISATION = "/verbalisation";
const ADRESSE_CONTROLE = "/controle-verification";

/** Onglets des écrans de l'agent. */
export default function NavigationAgent({ actif }) {
  return (
    <nav className="nav-agent" aria-label="Écrans de l'agent">
      <style>{STYLES}</style>
      <Link to={ADRESSE_CONTROLE} aria-current={actif === "controle" ? "page" : undefined}>
        Contrôler
      </Link>
      <Link to={ADRESSE_VERBALISATION} aria-current={actif === "verbalisation" ? "page" : undefined}>
        Verbaliser
      </Link>
      <Link to={ADRESSE_HISTORIQUE} aria-current={actif === "historique" ? "page" : undefined}>
        Historique
      </Link>
    </nav>
  );
}

const STYLES = `
  .nav-agent { display: flex; gap: 6px; padding: 4px; border-radius: 14px; background: ${theme.chip}; border: 1px solid ${theme.border}; }
  .nav-agent a {
    flex: 1; min-height: 44px; display: flex; align-items: center; justify-content: center; padding: 0 8px;
    border-radius: 10px; color: ${theme.muted}; font-size: 14px; font-weight: 700; text-decoration: none; text-align: center;
  }
  .nav-agent a:hover { color: ${theme.ink}; }
  .nav-agent a[aria-current="page"] { background: ${theme.surface}; color: ${theme.ink}; box-shadow: 0 1px 4px rgba(18, 21, 28, 0.08); }
  .nav-agent a:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
`;
