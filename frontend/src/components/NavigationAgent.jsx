import React from "react";
import { Link } from "react-router-dom";
import { peutAllouer } from "../allocations";
import { estGestionnaire } from "../occupation";
import { useSession } from "../session";
import { peutConsulterStatistiques } from "../statistiques";
import { theme } from "../theme";

/**
 * Adresses des écrans de l'agent : accueil (US11), contrôle (US10), verbalisation (US13), historique (US14), et du
 * gestionnaire : allocation des places (SCRUM-26), suivi de l'occupation dans le temps (US12), tableau de bord
 * analytique (US13 du Jira).
 */
export const ADRESSE_ACCUEIL_AGENT = "/agent";
export const ADRESSE_HISTORIQUE = "/controle-historique";
export const ADRESSE_VERBALISATION = "/verbalisation";
/** Écran d'allocation des places aux employés (SCRUM-26), réservé aux gestionnaires : leur onglet n'apparaît que pour eux. */
export const ADRESSE_ALLOCATIONS = "/allocations";
/** Suivi de l'occupation dans le temps (US12), réservé aux gestionnaires. */
export const ADRESSE_SUIVI_OCCUPATION = "/gestionnaire/occupation";
/** Tableau de bord analytique (US13 du Jira) : occupation moyenne, pics d'affluence, infractions. Gestionnaires. */
export const ADRESSE_STATISTIQUES = "/statistiques";

/**
 * Onglets des écrans de l'agent : Accueil et Historique, plus Occupation, Statistiques et Allocations pour un gestionnaire. Le contrôle et la
 * verbalisation se lancent depuis l'accueil (AccueilAgent.jsx) : leurs écrans sont des étapes de l'onglet Accueil,
 * qui reste alors sélectionné.
 */
export default function NavigationAgent({ actif }) {
  const session = useSession();
  const controle = actif === "accueil" || actif === "controle" || actif === "verbalisation";
  const gestionnaire = estGestionnaire(session?.utilisateur);
  const onglets = [
    // Le gestionnaire commence par ses propres outils ; le contrôle reste accessible.
    gestionnaire && [ADRESSE_SUIVI_OCCUPATION, "Occupation", actif === "occupation"],
    peutConsulterStatistiques(session?.utilisateur) && [ADRESSE_STATISTIQUES, "Statistiques", actif === "statistiques"],
    peutAllouer(session?.utilisateur) && [ADRESSE_ALLOCATIONS, "Allocations", actif === "allocations"],
    [ADRESSE_ACCUEIL_AGENT, "Contrôle", controle],
    [ADRESSE_HISTORIQUE, "Historique", actif === "historique"],
  ].filter(Boolean);
  return (
    <nav className="nav-agent" aria-label="Écrans de l'agent">
      <style>{STYLES}</style>
      {onglets.map(([adresse, libelle, courant]) => (
        <Link key={adresse} to={adresse} aria-current={courant ? "page" : undefined}>
          {libelle}
        </Link>
      ))}
    </nav>
  );
}

const STYLES = `
  .nav-agent { display: flex; gap: 24px; border-bottom: 1px solid ${theme.border}; overflow-x: auto; scrollbar-width: none; }
  .nav-agent::-webkit-scrollbar { display: none; }
  .nav-agent a {
    flex-shrink: 0; min-height: 44px; display: flex; align-items: center; margin-bottom: -1px;
    border-bottom: 2px solid transparent; color: ${theme.muted}; font-size: 14px; font-weight: 500; text-decoration: none;
  }
  .nav-agent a:hover { color: ${theme.ink}; }
  .nav-agent a[aria-current="page"] { color: ${theme.ink}; border-bottom-color: ${theme.ink}; font-weight: 600; }
  .nav-agent a:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  /* Cinq onglets pour un gestionnaire : ils défilent sur un petit téléphone. */
  @media (max-width: 400px) { .nav-agent { gap: 16px; } }
`;
