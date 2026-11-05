/**
 * Écran : Accueil de l'agent (onglet Contrôle)
 * User Story : US11 – Suivre l'occupation en temps réel (et résumé des US10, US13, US14)
 * Responsables : Daniel Murugarajah ; refonte sobre : Mélissa Tefit
 *
 * Premier écran de l'agent après sa connexion : /agent. Une seule requête, GET /api/agent/tableau-de-bord,
 * rafraîchie toutes les 30 secondes (et au retour sur l'onglet) :
 * - Contrôler une plaque : un champ et un bouton « Contrôler », qui ouvre le résultat (US10) ; c'est là que
 *   « Verbaliser » apparaît si le véhicule est en infraction. « Verbaliser sans contrôle » reste en lien discret
 *   (stationnement gênant par exemple).
 * - Aujourd'hui : une ligne (infractions relevées et montant), plus un rappel s'il reste des envois à reprendre.
 * - À contrôler : les véhicules dont le stationnement a expiré, du plus ancien dépassement au plus récent ; c'est le
 *   seul endroit où apparaît le nombre en rouge.
 * - Occupation : une ligne par parking (libres / total, %), le détail par zone s'ouvre au clic.
 */
import React, { useCallback, useEffect, useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import NavigationAgent, { ADRESSE_ACCUEIL_AGENT, ADRESSE_HISTORIQUE, ADRESSE_VERBALISATION } from "../components/NavigationAgent";
import { EcranStationnement, formatEuros } from "../components/Stationnement";
import { STYLES_AGENT } from "../components/StylesAgent";
import { normaliserPlaque, peutControler } from "../controle";
import { fetchTableauDeBord } from "../infractions";
import { seDeconnecter, useSession } from "../session";
import { EnTeteAgent, STYLES_CONTROLE } from "./ControleVerification";

const RAFRAICHISSEMENT_MS = 30_000;
const formatPourcent = new Intl.NumberFormat("fr-FR", { style: "percent", maximumFractionDigits: 0 });

/** "+25 min", "+1 h 05", "+2 j" */
function retard(minutes) {
  if (minutes < 60) return `+${minutes} min`;
  if (minutes < 24 * 60) return `+${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
  return `+${Math.floor(minutes / (24 * 60))} j`;
}

export default function AccueilAgent() {
  const session = useSession();
  const navigate = useNavigate();
  const agent = session != null && peutControler(session.utilisateur);

  const [tableau, setTableau] = useState(null);
  const [erreur, setErreur] = useState(null);

  const charger = useCallback(
    () =>
      fetchTableauDeBord()
        .then((resultat) => {
          setTableau(resultat);
          setErreur(null);
        })
        .catch(setErreur),
    []
  );

  // Chargement, puis toutes les 30 s tant que l'onglet est visible ; tout de suite quand on y revient.
  useEffect(() => {
    if (!agent) return undefined;
    charger();
    const minuterie = setInterval(() => {
      if (document.visibilityState === "visible") charger();
    }, RAFRAICHISSEMENT_MS);
    const auRetour = () => document.visibilityState === "visible" && charger();
    document.addEventListener("visibilitychange", auRetour);
    return () => {
      clearInterval(minuterie);
      document.removeEventListener("visibilitychange", auRetour);
    };
  }, [agent, charger]);

  if (!session) return <Navigate to="/connexion" replace state={{ retour: ADRESSE_ACCUEIL_AGENT }} />;
  if (!agent) return <Navigate to="/controle-verification" replace />;
  if (erreur?.code === "NON_AUTHENTIFIE") return <Navigate to="/connexion" replace state={{ retour: ADRESSE_ACCUEIL_AGENT }} />;

  function deconnecter() {
    seDeconnecter();
    navigate("/connexion", { replace: true });
  }

  const journee = tableau?.journee;

  return (
    <EcranStationnement large>
      <style>{STYLES_CONTROLE + STYLES_AGENT}</style>
      <div className="ag">
        <EnTeteAgent utilisateur={session.utilisateur} onDeconnecter={deconnecter} />
        <NavigationAgent actif="accueil" />

        {erreur && (
          <p role="alert" className="ag-erreur">
            {erreur.message}
            {tableau ? " Les chiffres affichés sont ceux de la dernière mise à jour." : ""}
          </p>
        )}

        <div className="ag-grille">
          <section>
            <ControlePlaque />
            {journee && (
              <p className="ag-jour">
                Aujourd'hui : <b>{journee.infractionsRelevees} infraction{journee.infractionsRelevees > 1 ? "s" : ""} · {formatEuros(journee.montantTotal)}</b>
              </p>
            )}
            {journee?.aReprendre > 0 && (
              <p className="ag-alerte">
                {journee.aReprendre} envoi{journee.aReprendre > 1 ? "s" : ""} au service de verbalisation à reprendre ·{" "}
                <Link to={ADRESSE_HISTORIQUE} className="ag-lien" style={{ color: "inherit", textDecoration: "underline" }}>
                  voir l'historique
                </Link>
              </p>
            )}
          </section>

          <section>
            <AControler total={tableau?.totalAControler} vehicules={tableau?.aControler} />
            <div className="ag-section">
              <h2>Occupation</h2>
              <Occupation parkings={tableau?.occupation} />
            </div>
          </section>
        </div>
      </div>
    </EcranStationnement>
  );
}

/** Une saisie, un bouton : le résultat du contrôle dit ensuite s'il faut verbaliser. */
function ControlePlaque() {
  const navigate = useNavigate();
  const [saisie, setSaisie] = useState("");
  const [erreur, setErreur] = useState(null);

  function controler(evenement) {
    evenement.preventDefault();
    if (saisie.trim() === "") {
      setErreur("Saisissez la plaque du véhicule.");
      return;
    }
    const plaque = normaliserPlaque(saisie);
    if (!plaque) {
      setErreur("Format attendu : AA-123-AA.");
      return;
    }
    navigate(`/controle-resultat?plaque=${plaque}`);
  }

  return (
    <form onSubmit={controler} noValidate>
      <h2>Contrôler une plaque</h2>
      <div className="ag-plaque">
        <input
          value={saisie}
          onChange={(e) => {
            setSaisie(e.target.value.toUpperCase());
            setErreur(null);
          }}
          placeholder="AA-123-AA"
          aria-label="Plaque d'immatriculation"
          autoComplete="off"
          autoCapitalize="characters"
          spellCheck={false}
          maxLength={12}
          aria-invalid={erreur != null}
          aria-describedby={erreur ? "ag-plaque-erreur" : undefined}
        />
        <button type="submit" className="ag-bouton">
          Contrôler
        </button>
      </div>
      {erreur && (
        <p id="ag-plaque-erreur" role="alert" className="ag-erreur">
          {erreur}
        </p>
      )}
      <p style={{ margin: "10px 0 0" }}>
        <Link to={ADRESSE_VERBALISATION} className="ag-lien">
          Verbaliser sans contrôle (stationnement gênant…)
        </Link>
      </p>
    </form>
  );
}

function AControler({ total, vehicules }) {
  return (
    <div>
      <div className="ag-titre-badge">
        <h2>À contrôler</h2>
        {total > 0 && <span className="ag-badge">{total}</span>}
      </div>
      {!vehicules && <div className="sta-squelette" style={{ height: 96 }} role="status" aria-label="Chargement" />}
      {vehicules?.length === 0 && <p className="ag-vide">Aucun dépassement en ce moment.</p>}
      {vehicules?.length > 0 && (
        <ul className="ag-liste">
          {vehicules.map((v) => (
            <li key={v.stationnementId} className="ag-vehicule">
              <div>
                <span className="ag-immat">{v.immatriculation}</span>
                <small>
                  {v.parking.replace(/^Parking /, "")} · {v.place}
                </small>
              </div>
              <span className="ag-retard">{retard(v.minutesDepassement)}</span>
              <Link to={`/controle-resultat?plaque=${v.immatriculation}`} className="ag-bouton ag-bouton--petit">
                Contrôler
              </Link>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function Occupation({ parkings }) {
  const [ouvert, setOuvert] = useState(null);
  if (!parkings) return <div className="sta-squelette" style={{ height: 140 }} role="status" aria-label="Chargement" />;
  return (
    <ul className="ag-liste">
      {parkings.map((p) => {
        const taux = p.places > 0 ? (p.places - p.libres) / p.places : 0;
        const estOuvert = ouvert === p.parkingId;
        return (
          <li key={p.parkingId}>
            <button
              type="button"
              className="ag-ligne-parking"
              onClick={() => setOuvert(estOuvert ? null : p.parkingId)}
              aria-expanded={estOuvert}
            >
              <span>{p.parking.replace(/^Parking /, "")}</span>
              <span className="ag-libres">
                {p.libres} libres / {p.places}
              </span>
              <span className="ag-pct">{formatPourcent.format(taux)}</span>
            </button>
            <div className="ag-barre" aria-hidden="true">
              <i style={{ width: `${Math.round(taux * 100)}%` }} />
            </div>
            {estOuvert && (
              <div className="ag-zones">
                {p.zones.map((z) => (
                  <div key={z.zoneId}>
                    <span>
                      Zone {z.zone} · niv. {z.niveau}
                    </span>
                    <span>{z.libres} libres</span>
                  </div>
                ))}
              </div>
            )}
          </li>
        );
      })}
    </ul>
  );
}
