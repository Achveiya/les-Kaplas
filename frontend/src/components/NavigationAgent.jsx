import React from "react";
import { Link } from "react-router-dom";
import { peutAllouer } from "../allocations";
import { estGestionnaire } from "../occupation";
import { useSession } from "../session";
import { theme } from "../theme";

/**
 * Adresses des écrans de l'agent : accueil (US11), contrôle (US10), verbalisation (US13), historique (US14), et du
 * gestionnaire : allocation des places (SCRUM-26), suivi de l'occupation dans le temps (US12).
 */
export const ADRESSE_ACCUEIL_AGENT = "/agent";
export const ADRESSE_HISTORIQUE = "/controle-historique";
export const ADRESSE_VERBALISATION = "/verbalisation";
/** Écran d'allocation des places aux employés (SCRUM-26), réservé aux gestionnaires : leur onglet n'apparaît que pour eux. */
export const ADRESSE_ALLOCATIONS = "/allocations";
/** Suivi de l'occupation dans le temps (US12), réservé aux gestionnaires. */
export const ADRESSE_SUIVI_OCCUPATION = "/gestionnaire/occupation";

/**
 * Onglets des écrans de l'agent : Accueil et Historique, plus Allocations et Occupation pour un gestionnaire. Le contrôle et la
 * verbalisation se lancent depuis l'accueil (AccueilAgent.jsx) : leurs écrans sont des étapes de l'onglet Accueil,
 * qui reste alors sélectionné.
 */
export default function NavigationAgent({ actif }) {
  const session = useSession();
  const accueil = actif === "accueil" || actif === "controle" || actif === "verbalisation";
  return (
    <nav className="nav-agent" aria-label="Écrans de l'agent">
      <style>{STYLES}</style>
      <Link to={ADRESSE_ACCUEIL_AGENT} aria-current={accueil ? "page" : undefined}>
        Accueil
      </Link>
      <Link to={ADRESSE_HISTORIQUE} aria-current={actif === "historique" ? "page" : undefined}>
        Historique
      </Link>
      {peutAllouer(session?.utilisateur) && (
        <Link to={ADRESSE_ALLOCATIONS} aria-current={actif === "allocations" ? "page" : undefined}>
          Allocations
        </Link>
      )}
      {estGestionnaire(session?.utilisateur) && (
        <Link to={ADRESSE_SUIVI_OCCUPATION} aria-current={actif === "occupation" ? "page" : undefined}>
          Occupation
        </Link>
      )}
    </nav>
  );
}

const STYLES = `
  .nav-agent { display: flex; gap: 6px; padding: 4px; border-radius: 14px; background: ${theme.chip}; border: 1px solid ${theme.border}; }
  .nav-agent a {
    flex: 1; min-width: 0; min-height: 44px; display: flex; align-items: center; justify-content: center; padding: 0 8px;
    border-radius: 10px; color: ${theme.muted}; font-size: 14px; font-weight: 700; text-decoration: none; text-align: center;
  }
  .nav-agent a:hover { color: ${theme.ink}; }
  .nav-agent a[aria-current="page"] { background: ${theme.surface}; color: ${theme.ink}; box-shadow: 0 1px 4px rgba(18, 21, 28, 0.08); }
  .nav-agent a:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  /* Quatre onglets pour un gestionnaire : ils doivent tenir sur un téléphone de 360 px. */
  @media (max-width: 400px) {
    .nav-agent { gap: 4px; }
    .nav-agent a { padding: 0 4px; font-size: 13px; }
  }
`;
