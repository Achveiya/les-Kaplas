/**
 * Écran : Contrôle — résultat de la vérification d'une plaque
 * User Story : US10 – Vérifier la plaque d'immatriculation (SCRUM-14)
 * Responsable : Mélissa Tefit (repris d'Achveiya Appudurai)
 *
 * Maquette de référence : artboard "10. Contrôle - résultat (US10)"
 *
 * Ouvert par ControleVerification.jsx : /controle-resultat?plaque=AB-123-CD. L'écran interroge
 * GET /api/controle/verifier?plaque=... avec la session de l'agent et affiche, en grand et à fort contraste :
 * - en vert "En règle" : le stationnement est payé et sa fin n'est pas dépassée ; aucune verbalisation n'est proposée ;
 * - en rouge "En infraction", avec le motif (stationnement expiré, ou aucun stationnement payé en cours) et
 *   l'action "Verbaliser" ;
 * - "Aucun véhicule trouvé" pour une plaque inconnue ; aucune verbalisation n'est créée ;
 * - un message d'erreur si la plaque est mal saisie, avec le retour à la saisie pour la corriger.
 * Sous le résultat : le véhicule et le stationnement contrôlé, puis "Retour à l'accueil" (AccueilAgent.jsx, où se
 * saisit la plaque suivante).
 *
 * Le contrôle ne fait que lire. "Verbaliser ce véhicule" ouvre l'écran de verbalisation (US13, Verbalisation.jsx)
 * avec la plaque et le motif du contrôle.
 */
import React, { useEffect, useState } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import { ADRESSE_ACCUEIL_AGENT, ADRESSE_VERBALISATION } from "../components/NavigationAgent";
import { EcranStationnement, formatHeure } from "../components/Stationnement";
import { peutControler, verifierPlaque } from "../controle";
import { seDeconnecter, useSession } from "../session";
import { ADRESSE_CONTROLE, EnTeteAgent, STYLES_CONTROLE } from "./ControleVerification";

const NOMS_VEHICULES = { VOITURE: "Voiture", MOTO: "Moto", UTILITAIRE: "Utilitaire" };
const formatDateHeure = new Intl.DateTimeFormat("fr-FR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" });

/** L'heure seule si la date est celle du contrôle, sinon le jour et l'heure. */
function formatMoment(date, reference) {
  return new Date(date).toDateString() === new Date(reference).toDateString() ? formatHeure(date) : formatDateHeure.format(new Date(date));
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
      .then((resultat) => {
        if (!annule) setControle(resultat);
      })
      .catch((echec) => {
        if (!annule) setErreur(echec);
      });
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

  const enRegle = controle?.statut === "EN_REGLE";

  return (
    <EcranStationnement>
      <style>{STYLES_CONTROLE}</style>
      <EnTeteAgent utilisateur={session.utilisateur} onDeconnecter={deconnecter} />

      {!controle && !erreur && (
        <div role="status" aria-label="Vérification de la plaque" className="sta-squelette" style={{ height: 220, borderRadius: 16 }} />
      )}

      {erreur?.code === "VEHICULE_INCONNU" && (
        <section className="ctl-verdict ctl-verdict--inconnu" role="status">
          <span className="ctl-immat">{plaque}</span>
          <strong>Aucun véhicule trouvé</strong>
          <span>Aucun véhicule correspondant à cette plaque n'est enregistré. Aucune verbalisation n'est créée.</span>
        </section>
      )}
      {erreur && erreur.code !== "VEHICULE_INCONNU" && (
        <p role="alert" className="ctl-erreur">
          {erreur.message}
        </p>
      )}

      {controle && (
        <>
          <section className={`ctl-verdict ${enRegle ? "ctl-verdict--regle" : "ctl-verdict--infraction"}`} role="status">
            <VerdictIcon enRegle={enRegle} />
            <span className="ctl-immat">{controle.immatriculation}</span>
            <strong>{enRegle ? "En règle" : "En infraction"}</strong>
            <span>{enRegle ? `Stationnement valide jusqu'à ${formatMoment(controle.finPrevue, controle.controleLe)}.` : controle.messageMotif}</span>
          </section>

          <section className="sta-carte" aria-label="Véhicule et stationnement contrôlés">
            <div className="sta-lignes">
              <div className="sta-ligne">
                Véhicule <strong>{NOMS_VEHICULES[controle.typeVehicule] ?? controle.typeVehicule}</strong>
              </div>
              <div className="sta-ligne">
                Stationnement <strong>{enRegle ? "Valide" : controle.motif === "STATIONNEMENT_EXPIRE" ? "Expiré" : "Aucun en cours"}</strong>
              </div>
              {controle.place && (
                <>
                  <div className="sta-ligne">
                    Parking <strong>{controle.parking}</strong>
                  </div>
                  <div className="sta-ligne">
                    Place
                    <strong>
                      {controle.place} · Zone {controle.zone} · Niveau {controle.niveau}
                    </strong>
                  </div>
                  <div className="sta-ligne">
                    Payé
                    <strong>
                      {formatMoment(controle.debut, controle.controleLe)} → {formatMoment(controle.finPrevue, controle.controleLe)}
                    </strong>
                  </div>
                </>
              )}
              <div className="sta-ligne">
                Contrôlé à <strong>{formatHeure(controle.controleLe)}</strong>
              </div>
            </div>
          </section>

          {controle.verbalisationPossible && (
            <Link
              to={`${ADRESSE_VERBALISATION}?plaque=${controle.immatriculation}&motif=${controle.motif ?? ""}`}
              className="sta-bouton ctl-verbaliser"
            >
              Verbaliser ce véhicule
            </Link>
          )}
        </>
      )}

      <Link to={ADRESSE_ACCUEIL_AGENT} className={controle?.verbalisationPossible ? "sta-bouton sta-bouton--secondaire" : "sta-bouton"}>
        Retour à l'accueil
      </Link>
    </EcranStationnement>
  );
}

function VerdictIcon({ enRegle }) {
  return (
    <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="12" cy="12" r="10" />
      {enRegle ? (
        <polyline points="7.5 12.5 10.8 15.8 16.5 9" />
      ) : (
        <>
          <line x1="8.5" y1="8.5" x2="15.5" y2="15.5" />
          <line x1="15.5" y1="8.5" x2="8.5" y2="15.5" />
        </>
      )}
    </svg>
  );
}
