/**
 * Écran : Contrôle — vérification d'une plaque
 * User Story : US10 – Vérifier la plaque d'immatriculation (SCRUM-14)
 * Responsable : Mélissa Tefit (repris d'Achveiya Appudurai)
 *
 * Maquette de référence : artboard "9. Contrôle - vérification (US10)"
 *
 * Écran de l'agent de contrôle (après sa connexion, l'agent arrive sur AccueilAgent.jsx, qui a aussi la saisie de plaque).
 * Il saisit une plaque dans un grand champ, lisible sur
 * le terrain, puis "Vérifier" ouvre le résultat (ControleResultat.jsx : /controle-resultat?plaque=AB-123-CD).
 *
 * - Plaque mal saisie : un message d'erreur invite à la corriger, sans appeler le serveur. Le format attendu est
 *   celui des plaques actuelles, AA-123-AA ; les minuscules, les espaces et l'absence de tirets sont acceptés.
 * - L'écran est réservé aux agents : sans session il renvoie à la connexion, et un compte conducteur y lit que
 *   l'écran ne lui est pas destiné.
 *
 * Seule la vérification par plaque est faite ; la vérification par badge prévue au départ ne l'est pas.
 * Les onglets en haut mènent à l'accueil de l'agent et à l'historique des infractions (US11, US14).
 */
import React, { useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import NavigationAgent from "../components/NavigationAgent";
import { EcranStationnement } from "../components/Stationnement";
import { normaliserPlaque, peutControler } from "../controle";
import { seDeconnecter, useSession } from "../session";
import { theme } from "../theme";

export const ADRESSE_CONTROLE = "/controle-verification";

export default function ControleVerification() {
  const session = useSession();
  const navigate = useNavigate();
  const [saisie, setSaisie] = useState("");
  const [erreur, setErreur] = useState(null);

  if (!session) return <Navigate to="/connexion" replace state={{ retour: ADRESSE_CONTROLE }} />;
  const { utilisateur } = session;

  function deconnecter() {
    seDeconnecter();
    navigate("/connexion", { replace: true });
  }

  function verifier(evenement) {
    evenement.preventDefault();
    const plaque = normaliserPlaque(saisie);
    if (!plaque) {
      setErreur(
        saisie.trim() === ""
          ? "Saisissez la plaque d'immatriculation du véhicule à contrôler."
          : "Le format de la plaque est invalide. Corrigez-la : le format attendu est AA-123-AA."
      );
      document.getElementById("plaque")?.focus();
      return;
    }
    navigate(`/controle-resultat?plaque=${plaque}`);
  }

  return (
    <EcranStationnement>
      <style>{STYLES_CONTROLE}</style>
      <EnTeteAgent utilisateur={utilisateur} onDeconnecter={deconnecter} />
      {peutControler(utilisateur) && <NavigationAgent actif="controle" />}

      {!peutControler(utilisateur) ? (
        <section className="sta-carte" role="alert">
          <h1 className="ctl-titre">Écran réservé aux agents</h1>
          <p className="ctl-texte">
            Le contrôle des véhicules est réservé aux agents de contrôle. Votre compte est un compte conducteur.
          </p>
          <Link to="/" className="sta-bouton sta-bouton--secondaire">
            Retour à la carte
          </Link>
        </section>
      ) : (
        <form onSubmit={verifier} className="sta-carte ctl-formulaire" noValidate>
          <h1 className="ctl-titre">Contrôler un véhicule</h1>
          <label htmlFor="plaque" className="ctl-texte">
            Plaque d'immatriculation
          </label>
          <input
            id="plaque"
            className="ctl-plaque"
            value={saisie}
            onChange={(e) => {
              setSaisie(e.target.value.toUpperCase());
              setErreur(null);
            }}
            placeholder="AA-123-AA"
            autoComplete="off"
            autoCapitalize="characters"
            spellCheck={false}
            maxLength={12}
            aria-invalid={erreur != null}
            aria-describedby={erreur ? "plaque-erreur" : "plaque-aide"}
            autoFocus
          />
          {erreur ? (
            <p id="plaque-erreur" role="alert" className="ctl-erreur">
              {erreur}
            </p>
          ) : (
            <p id="plaque-aide" className="ctl-aide">
              Format AA-123-AA. Les tirets et les majuscules sont facultatifs.
            </p>
          )}
          <button type="submit" className="sta-bouton">
            Vérifier
          </button>
        </form>
      )}
    </EcranStationnement>
  );
}

/** En-tête des écrans de l'agent : son nom, son rôle et la déconnexion. */
export function EnTeteAgent({ utilisateur, onDeconnecter }) {
  return (
    <header className="ctl-entete">
      <div>
        <strong>
          {utilisateur.prenom} {utilisateur.nom}
        </strong>
        <span>
          {utilisateur.role === "GESTIONNAIRE"
            ? "Gestionnaire · Park & See"
            : peutControler(utilisateur)
              ? "Agent de contrôle · Park & See"
              : "Compte conducteur · Park & See"}
        </span>
      </div>
      <button type="button" onClick={onDeconnecter}>
        Se déconnecter
      </button>
    </header>
  );
}

/** Styles des deux écrans de contrôle : gros caractères et forts contrastes, pour un usage en extérieur. */
export const STYLES_CONTROLE = `
  .ctl-entete { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 4px; }
  .ctl-entete div { min-width: 0; display: flex; flex-direction: column; gap: 2px; }
  .ctl-entete strong { font-size: 16px; font-weight: 800; overflow-wrap: anywhere; }
  .ctl-entete span { font-size: 13px; color: ${theme.muted}; }
  .ctl-entete button {
    flex-shrink: 0; cursor: pointer; min-height: 44px; padding: 0 14px; border-radius: 12px;
    border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink};
    font-family: inherit; font-size: 13.5px; font-weight: 700;
  }
  .ctl-entete button:focus-visible, .ctl-plaque:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .ctl-titre { margin: 0; font-size: 22px; font-weight: 800; }
  .ctl-texte { margin: 0; font-size: 15px; line-height: 1.45; color: ${theme.muted}; }
  .ctl-formulaire { gap: 14px; padding: 22px 18px; }
  .ctl-formulaire label { font-weight: 700; color: ${theme.ink}; }
  .ctl-plaque {
    width: 100%; box-sizing: border-box; min-height: 76px; padding: 0 12px; border-radius: 14px;
    border: 2px solid ${theme.ink}; background: ${theme.surface}; color: ${theme.ink};
    font: 800 34px ui-monospace, SFMono-Regular, Menlo, monospace; letter-spacing: 0.06em; text-align: center; text-transform: uppercase;
  }
  .ctl-plaque::placeholder { color: ${theme.mutedLight}; font-weight: 600; }
  .ctl-plaque[aria-invalid="true"] { border-color: ${theme.danger}; }
  .ctl-aide { margin: 0; font-size: 13px; color: ${theme.muted}; text-align: center; }
  .ctl-erreur { margin: 0; padding: 12px 14px; border-radius: 12px; background: #FEF2F2; border: 1px solid #FECACA; color: #991B1B; font-size: 14.5px; font-weight: 600; line-height: 1.4; }

  .ctl-verdict { display: flex; flex-direction: column; align-items: center; gap: 10px; padding: 26px 18px; border-radius: 16px; color: #FFFFFF; text-align: center; }
  .ctl-verdict--regle { background: #166534; }
  .ctl-verdict--infraction { background: #B91C1C; }
  .ctl-verdict--inconnu { background: ${theme.ink}; }
  .ctl-verdict strong { font-size: 28px; font-weight: 800; letter-spacing: 0.01em; }
  .ctl-verdict span { font-size: 16px; font-weight: 600; line-height: 1.4; }
  .ctl-verdict .ctl-immat { padding: 6px 14px; border-radius: 10px; background: #FFFFFF; color: ${theme.ink}; font: 800 24px ui-monospace, SFMono-Regular, Menlo, monospace; letter-spacing: 0.05em; }
  .ctl-verbaliser { background: #B91C1C; border-color: #B91C1C; }
  .ctl-note { margin: 0; padding: 12px 14px; border-radius: 12px; background: ${theme.warningBg}; border: 1px solid ${theme.warningBorder}; color: ${theme.warningText}; font-size: 14px; line-height: 1.45; }
  @media (min-width: 900px) {
    .ctl-plaque { font-size: 40px; min-height: 88px; }
    .ctl-verdict strong { font-size: 32px; }
  }
`;
