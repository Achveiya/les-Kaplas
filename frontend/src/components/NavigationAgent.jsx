import React from "react";
import { Link } from "react-router-dom";
import { peutAllouer } from "../allocations";
import { useSession } from "../session";
import { peutConsulterStatistiques } from "../statistiques";
import { theme } from "../theme";

/** Adresses des écrans de l'agent : accueil (US11), contrôle (US10), verbalisation (US13), historique (US14). */
export const ADRESSE_ACCUEIL_AGENT = "/agent";
export const ADRESSE_HISTORIQUE = "/controle-historique";
export const ADRESSE_VERBALISATION = "/verbalisation";
/** Écran d'allocation des places aux employés (SCRUM-26), réservé aux gestionnaires : leur onglet n'apparaît que pour eux. */
export const ADRESSE_ALLOCATIONS = "/allocations";
/** Tableau de bord analytique (US13 du Jira), réservé aux gestionnaires : leur onglet n'apparaît que pour eux. */
export const ADRESSE_STATISTIQUES = "/statistiques";

/**
 * Onglets des écrans de l'agent : Accueil et Historique (plus Statistiques et Allocations pour un gestionnaire). Le contrôle et la verbalisation se lancent depuis l'accueil
 * (AccueilAgent.jsx) : leurs écrans sont des étapes de l'onglet Accueil, qui reste alors sélectionné.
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
      {peutConsulterStatistiques(session?.utilisateur) && (
        <Link to={ADRESSE_STATISTIQUES} aria-current={actif === "statistiques" ? "page" : undefined}>
          Statistiques
        </Link>
      )}
      {peutAllouer(session?.utilisateur) && (
        <Link to={ADRESSE_ALLOCATIONS} aria-current={actif === "allocations" ? "page" : undefined}>
          Allocations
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
`;
