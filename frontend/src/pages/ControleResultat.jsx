/**
 * Écran : Contrôle — résultat de la vérification d'une plaque
 * User Story : US10 – Vérifier la plaque d'immatriculation (SCRUM-14)
 * Responsable : Mélissa Tefit (repris d'Achveiya Appudurai)
 *
 * Ouvert depuis l'accueil de l'agent : /controle-resultat?plaque=AB-123-CD (GET /api/controle/verifier).
 * L'écran reste neutre et factuel : l'agent constate, il n'accuse pas. Fond blanc, la plaque, une petite étiquette :
 * - « En infraction » (rouge) : le chiffre principal est le dépassement (« +42 min ») ; bouton « Verbaliser » foncé ;
 * - « Dépassement léger » (orange) : moins de {@link TOLERANCE_MIN} minutes de dépassement ; la verbalisation reste
 *   possible mais le bouton est seulement bordé de rouge. Plus juste pour le client ;
 * - « En règle » (vert) : le temps restant, pas de bouton ;
 * - « Aucun stationnement » quand le véhicule n'a aucun stationnement payé en cours.
 * Puis trois lignes : véhicule, place, contrôlé à. « Retour » est un simple lien.
 */
import React, { useEffect, useState } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import NavigationAgent, { ADRESSE_ACCUEIL_AGENT, ADRESSE_VERBALISATION } from "../components/NavigationAgent";
import { EcranStationnement, formatHeure } from "../components/Stationnement";
import { STYLES_AGENT } from "../components/StylesAgent";
import { peutControler, verifierPlaque } from "../controle";
import { seDeconnecter, useSession } from "../session";
import { ADRESSE_CONTROLE, EnTeteAgent, STYLES_CONTROLE } from "./ControleVerification";

/** En dessous de ce dépassement, l'écran parle de « dépassement léger ». */
export const TOLERANCE_MIN = 10;
const NOMS_VEHICULES = { VOITURE: "Voiture", MOTO: "Moto", UTILITAIRE: "Utilitaire" };

function duree(minutes) {
  if (minutes < 60) return `${minutes} min`;
  return `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
}

/** Ce que l'écran affiche, selon le résultat du serveur. */
function lecture(controle) {
  const controleLe = new Date(controle.controleLe).getTime();
  const fin = controle.finPrevue ? new Date(controle.finPrevue).getTime() : null;
  if (controle.statut === "EN_REGLE") {
    const reste = Math.max(0, Math.round((fin - controleLe) / 60_000));
    return { cle: "ok", etiquette: "En règle", grand: duree(reste), sous: `restantes · payé jusqu'à ${formatHeure(controle.finPrevue)}` };
  }
  if (controle.motif === "STATIONNEMENT_EXPIRE" && fin != null) {
    const depassement = Math.max(0, Math.round((controleLe - fin) / 60_000));
    const leger = depassement < TOLERANCE_MIN;
    return {
      cle: leger ? "leger" : "ko",
      etiquette: leger ? "Dépassement léger" : "En infraction",
      grand: `+${duree(depassement)}`,
      sous: `Payé jusqu'à ${formatHeure(controle.finPrevue)}${leger ? ` · tolérance ${TOLERANCE_MIN} min` : ""}`,
    };
  }
  return { cle: "ko", etiquette: "En infraction", grand: "Aucun paiement", sous: "Pas de stationnement payé en cours pour ce véhicule" };
}

export default function ControleResultat() {
  const session = useSession();
  const navigate = useNavigate();
  const [parametres] = useSearchParams();
  const plaque = parametres.get("plaque");

  const [controle, setControle] = useState(null);
  const [erreur, setErreur] = useState(null);
  const agent = session != null && peutControler(session.utilisateur);

  useEffect(() => {
    if (!agent || !plaque) return undefined;
    let annule = false;
    setControle(null);
    setErreur(null);
    verifierPlaque(plaque)
      .then((resultat) => !annule && setControle(resultat))
      .catch((echec) => !annule && setErreur(echec));
    return () => {
      annule = true;
    };
  }, [agent, plaque]);

  if (!session) return <Navigate to="/connexion" replace state={{ retour: ADRESSE_CONTROLE }} />;
  if (!agent || !plaque) return <Navigate to={ADRESSE_ACCUEIL_AGENT} replace />;

  function deconnecter() {
    seDeconnecter();
    navigate("/connexion", { replace: true });
  }

  const vue = controle ? lecture(controle) : null;

  return (
    <EcranStationnement large>
      <style>{STYLES_CONTROLE + STYLES_AGENT}</style>
      <div className="ag">
        <EnTeteAgent utilisateur={session.utilisateur} onDeconnecter={deconnecter} />
        <NavigationAgent actif="controle" />

        <div className="ag-resultat">
          <Link to={ADRESSE_ACCUEIL_AGENT} className="ag-lien" style={{ display: "inline-block", marginTop: 20 }}>
            ← Retour
          </Link>

          {!controle && !erreur && <div role="status" aria-label="Vérification de la plaque" className="sta-squelette" style={{ height: 220, marginTop: 16 }} />}

          {erreur?.code === "VEHICULE_INCONNU" && (
            <section role="status">
              <div className="ag-resultat-tete">
                <span className="ag-immat">{plaque}</span>
                <span className="ag-etiquette ag-etiquette--neutre">Inconnu</span>
              </div>
              <p className="ag-sous" style={{ marginTop: 24 }}>
                Aucun véhicule n'est enregistré avec cette plaque. Rien n'a été créé.
              </p>
            </section>
          )}
          {erreur && erreur.code !== "VEHICULE_INCONNU" && (
            <p role="alert" className="ag-erreur">
              {erreur.message}
            </p>
          )}

          {controle && (
            <section role="status" aria-label="Résultat du contrôle">
              <div className="ag-resultat-tete">
                <span className="ag-immat">{controle.immatriculation}</span>
                <span className={`ag-etiquette ag-etiquette--${vue.cle}`}>{vue.etiquette}</span>
              </div>
              <p className="ag-grand">{vue.grand}</p>
              <p className="ag-sous">{vue.sous}</p>

              <dl className="ag-details">
                <div>
                  <dt>Véhicule</dt>
                  <dd>{NOMS_VEHICULES[controle.typeVehicule] ?? controle.typeVehicule}</dd>
                </div>
                {controle.place && (
                  <div>
                    <dt>Place</dt>
                    <dd>
                      {controle.parking.replace(/^Parking /, "")} · {controle.place} · niv. {controle.niveau}
                    </dd>
                  </div>
                )}
                <div>
                  <dt>Contrôlé à</dt>
                  <dd>{formatHeure(controle.controleLe)}</dd>
                </div>
              </dl>

              {controle.verbalisationPossible && (
                <Link
                  to={`${ADRESSE_VERBALISATION}?plaque=${controle.immatriculation}&motif=${controle.motif ?? ""}`}
                  className={vue.cle === "leger" ? "ag-bouton ag-bouton--bloc ag-bouton--contour" : "ag-bouton ag-bouton--bloc"}
                >
                  Verbaliser
                </Link>
              )}
            </section>
          )}
        </div>
      </div>
    </EcranStationnement>
  );
}
