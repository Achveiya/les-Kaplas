/**
 * Écran : Résultat d'une verbalisation (agent)
 * User Story : US13 – Verbaliser un conducteur
 * Responsable : Daniel Murugarajah
 *
 * Ouvert après « Valider et transmettre » : /verbalisation-resultat?id=12 (GET /api/infractions/{id}).
 * L'infraction est toujours enregistrée ; le bandeau dit où en est son envoi à l'API de verbalisation à distance :
 * - « Infraction transmise » (vert), avec le numéro de l'avis de contravention ;
 * - « Transmission en attente » (orange) : le service ne répond pas, l'envoi est retenté automatiquement ; l'agent
 *   peut aussi « Réessayer maintenant » (POST /api/infractions/{id}/transmission) ;
 * - « Transmission en échec » : tentatives épuisées, l'agent peut réessayer ;
 * - « Refusée par le service distant » (rouge), avec le motif du refus.
 */
import React, { useEffect, useState } from "react";
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import PhotoPreuve from "../components/PhotoPreuve";
import NavigationAgent, { ADRESSE_ACCUEIL_AGENT, ADRESSE_HISTORIQUE, ADRESSE_VERBALISATION } from "../components/NavigationAgent";
import { EcranStationnement, formatEuros, formatHeure } from "../components/Stationnement";
import { peutControler } from "../controle";
import { fetchInfraction, MOTIFS, retransmettre } from "../infractions";
import { seDeconnecter, useSession } from "../session";
import { theme } from "../theme";
import { ADRESSE_CONTROLE, EnTeteAgent, STYLES_CONTROLE } from "./ControleVerification";

const NOMS_VEHICULES = { VOITURE: "Voiture", MOTO: "Moto", UTILITAIRE: "Utilitaire" };
const formatDate = new Intl.DateTimeFormat("fr-FR", { day: "2-digit", month: "2-digit", year: "numeric" });

const BANDEAUX = {
  TRANSMISE: {
    classe: "vrr-bandeau--transmise",
    titre: "Infraction transmise",
    texte: (i) => (
      <>
        Avis de contravention n° <span className="vrr-numero">{i.referenceExterne}</span>
      </>
    ),
  },
  EN_ATTENTE: {
    classe: "vrr-bandeau--attente",
    titre: "Enregistrée · transmission en attente",
    texte: () =>
      "Le service de verbalisation à distance ne répond pas. L'infraction est enregistrée et son envoi sera retenté automatiquement.",
  },
  ECHEC: {
    classe: "vrr-bandeau--echec",
    titre: "Enregistrée · transmission en échec",
    texte: (i) =>
      `Le service distant n'a pas répondu après ${i.tentativesTransmission} tentatives. Réessayez plus tard ou signalez-le à un gestionnaire.`,
  },
  REJETEE: {
    classe: "vrr-bandeau--rejetee",
    titre: "Refusée par le service distant",
    texte: (i) => `${i.messageTransmission ?? "Avis refusé."} L'infraction reste enregistrée pour être reprise par un gestionnaire.`,
  },
};

export default function VerbalisationResultat() {
  const session = useSession();
  const navigate = useNavigate();
  const [parametres] = useSearchParams();
  const id = parametres.get("id");
  const photoEchec = useLocation().state?.photoEchec === true;
  const agent = session != null && peutControler(session.utilisateur);

  const [infraction, setInfraction] = useState(null);
  const [erreur, setErreur] = useState(null);
  const [envoi, setEnvoi] = useState(false);

  useEffect(() => {
    if (!agent || !id) return undefined;
    let annule = false;
    fetchInfraction(id)
      .then((resultat) => !annule && setInfraction(resultat))
      .catch((echec) => !annule && setErreur(echec));
    return () => {
      annule = true;
    };
  }, [agent, id]);

  if (!session) return <Navigate to="/connexion" replace state={{ retour: ADRESSE_VERBALISATION }} />;
  if (!agent || !id) return <Navigate to={ADRESSE_CONTROLE} replace />;

  function deconnecter() {
    seDeconnecter();
    navigate("/connexion", { replace: true });
  }

  async function reessayer() {
    setEnvoi(true);
    setErreur(null);
    try {
      setInfraction(await retransmettre(id));
    } catch (echec) {
      setErreur(echec);
    } finally {
      setEnvoi(false);
    }
  }

  const bandeau = infraction && BANDEAUX[infraction.statutTransmission];
  const peutReessayer = infraction?.statutTransmission === "EN_ATTENTE" || infraction?.statutTransmission === "ECHEC";

  return (
    <EcranStationnement>
      <style>{STYLES_CONTROLE}</style>
      <style>{STYLES_RESULTAT}</style>
      <EnTeteAgent utilisateur={session.utilisateur} onDeconnecter={deconnecter} />
      <NavigationAgent actif="verbalisation" />

      {!infraction && !erreur && (
        <div role="status" aria-label="Chargement de l'infraction" className="sta-squelette" style={{ height: 180, borderRadius: 16 }} />
      )}
      {erreur && (
        <p role="alert" className="ctl-erreur">
          {erreur.message}
        </p>
      )}

      {infraction && (
        <>
          <section className={`vrr-bandeau ${bandeau.classe}`} role="status" aria-live="polite">
            <IconeTransmission statut={infraction.statutTransmission} />
            <span className="ctl-immat">{infraction.immatriculation}</span>
            <strong>{bandeau.titre}</strong>
            <span>{bandeau.texte(infraction)}</span>
          </section>

          {peutReessayer && (
            <button type="button" className="sta-bouton sta-bouton--secondaire" onClick={reessayer} disabled={envoi}>
              {envoi ? "Transmission…" : "Réessayer maintenant"}
            </button>
          )}

          <section className="sta-carte" aria-label="Infraction enregistrée">
            <div className="sta-lignes">
              <div className="sta-ligne">
                Motif <strong>{MOTIFS[infraction.motif] ?? infraction.motif}</strong>
              </div>
              <div className="sta-ligne">
                Montant <strong>{infraction.montant != null ? formatEuros(infraction.montant) : "—"}</strong>
              </div>
              <div className="sta-ligne">
                Constaté le{" "}
                <strong>
                  {formatDate.format(new Date(infraction.dateInfraction))} à {formatHeure(infraction.dateInfraction)}
                </strong>
              </div>
              <div className="sta-ligne">
                Lieu
                <strong>
                  {infraction.parking} · Zone {infraction.zone}
                  {infraction.place ? ` · Place ${infraction.place}` : ""}
                </strong>
              </div>
              {infraction.typeVehicule && (
                <div className="sta-ligne">
                  Véhicule <strong>{NOMS_VEHICULES[infraction.typeVehicule] ?? infraction.typeVehicule}</strong>
                </div>
              )}
              {infraction.commentaire && (
                <div className="sta-ligne">
                  Commentaire <strong>{infraction.commentaire}</strong>
                </div>
              )}
              <div className="sta-ligne">
                Agent <strong>{infraction.agent}</strong>
              </div>
              <div className="sta-ligne">
                Référence interne <strong>PS-{String(infraction.id).padStart(6, "0")}</strong>
              </div>
            </div>
            {infraction.photo && <PhotoPreuve infractionId={infraction.id} hauteur={240} />}
            {photoEchec && !infraction.photo && (
              <p className="sta-note" style={{ textAlign: "left", color: theme.dangerText ?? "#b91c1c" }}>
                L'infraction est enregistrée, mais la photo n'a pas pu être jointe.
              </p>
            )}
          </section>
        </>
      )}

      <Link to={ADRESSE_ACCUEIL_AGENT} className="sta-bouton">
        Retour à l'accueil
      </Link>
      <Link to={`${ADRESSE_HISTORIQUE}?periode=jour`} className="sta-bouton sta-bouton--secondaire">
        Voir l'historique du jour
      </Link>
    </EcranStationnement>
  );
}

function IconeTransmission({ statut }) {
  return (
    <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="12" cy="12" r="10" />
      {statut === "TRANSMISE" && <polyline points="7.5 12.5 10.8 15.8 16.5 9" />}
      {(statut === "EN_ATTENTE" || statut === "ECHEC") && <polyline points="12 7 12 12 15.5 14" />}
      {statut === "REJETEE" && (
        <>
          <line x1="8.5" y1="8.5" x2="15.5" y2="15.5" />
          <line x1="15.5" y1="8.5" x2="8.5" y2="15.5" />
        </>
      )}
    </svg>
  );
}

const STYLES_RESULTAT = `
  .vrr-bandeau { display: flex; flex-direction: column; align-items: center; gap: 10px; padding: 24px 18px; border-radius: 16px; color: #FFFFFF; text-align: center; }
  .vrr-bandeau strong { font-size: 24px; font-weight: 800; line-height: 1.2; }
  .vrr-bandeau > span:last-child { font-size: 15px; font-weight: 600; line-height: 1.45; overflow-wrap: anywhere; }
  .vrr-numero { white-space: nowrap; font-variant-numeric: tabular-nums; }
  .vrr-bandeau--transmise { background: #166534; }
  .vrr-bandeau--attente { background: #B45309; }
  .vrr-bandeau--echec { background: #7C2D12; }
  .vrr-bandeau--rejetee { background: #B91C1C; }
  .vrr-bandeau .ctl-immat { padding: 6px 14px; border-radius: 10px; background: #FFFFFF; color: ${theme.ink}; font: 800 22px ui-monospace, SFMono-Regular, Menlo, monospace; letter-spacing: 0.05em; }
`;
