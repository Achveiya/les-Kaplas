/**
 * Écran : Historique des infractions (agent)
 * User Story : US14 – Consulter l'historique des infractions d'une zone
 * Responsable : Daniel Murugarajah
 *
 * Écran de l'agent de contrôle, ouvert depuis l'écran de contrôle : /controle-historique.
 * - En haut, les filtres : parking, période (aujourd'hui, 7 jours, 30 jours, tout), motif et plaque.
 * - Puis le regroupement par zone (GET /api/infractions/par-zone) : une carte par zone avec son nombre
 *   d'infractions sur la période et le détail par motif. Toucher une carte filtre la liste sur cette zone ;
 *   « Toutes les zones » retire ce filtre.
 * - Enfin la liste (GET /api/infractions), de la plus récente à la plus ancienne, 20 par 20 (« Afficher plus »).
 *
 * Les filtres sont gardés dans l'adresse (?zoneId=3&periode=7j&motif=...) : un rechargement ou un retour arrière
 * retrouve la même vue. L'écran ne fait que lire : la verbalisation relève de l'US13 (Verbalisation.jsx). Chaque
 * ligne dit aussi où en est l'envoi au service de verbalisation à distance (numéro d'avis, attente, refus).
 */
import React, { useEffect, useMemo, useState } from "react";
import PhotoPreuve from "../components/PhotoPreuve";
import { Navigate, useNavigate, useSearchParams } from "react-router-dom";
import NavigationAgent, { ADRESSE_HISTORIQUE } from "../components/NavigationAgent";
import { EcranStationnement, formatEuros } from "../components/Stationnement";
import { normaliserPlaque, peutControler } from "../controle";
import { fetchHistoriqueInfractions, fetchInfractionsParZone, MOTIFS, STATUTS, TRANSMISSIONS } from "../infractions";
import { seDeconnecter, useSession } from "../session";
import { theme } from "../theme";
import { ADRESSE_CONTROLE, EnTeteAgent, STYLES_CONTROLE } from "./ControleVerification";

const TAILLE_PAGE = 20;

/** Périodes proposées : nombre de jours, aujourd'hui compris (null = tout l'historique). */
const PERIODES = [
  { cle: "jour", libelle: "Aujourd'hui", jours: 1 },
  { cle: "7j", libelle: "7 derniers jours", jours: 7 },
  { cle: "30j", libelle: "30 derniers jours", jours: 30 },
  { cle: "tout", libelle: "Tout l'historique", jours: null },
];
const PERIODE_PAR_DEFAUT = "30j";

const NOMS_VEHICULES = { VOITURE: "Voiture", MOTO: "Moto", UTILITAIRE: "Utilitaire" };
const formatDate = new Intl.DateTimeFormat("fr-FR", { day: "2-digit", month: "2-digit", year: "numeric" });
const formatHeure = new Intl.DateTimeFormat("fr-FR", { hour: "2-digit", minute: "2-digit" });
const formatCourt = new Intl.DateTimeFormat("fr-FR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" });

/** Jour local au format AAAA-MM-JJ (celui qu'attend l'API), `decalage` jours avant aujourd'hui. */
function jourIso(decalage = 0) {
  const date = new Date();
  date.setDate(date.getDate() - decalage);
  const mois = String(date.getMonth() + 1).padStart(2, "0");
  const jour = String(date.getDate()).padStart(2, "0");
  return `${date.getFullYear()}-${mois}-${jour}`;
}

/** Bornes { du, au } de la période choisie ; vides pour tout l'historique. */
function bornes(cle) {
  const periode = PERIODES.find((p) => p.cle === cle) ?? PERIODES.find((p) => p.cle === PERIODE_PAR_DEFAUT);
  return periode.jours == null ? {} : { du: jourIso(periode.jours - 1), au: jourIso(0) };
}

export default function HistoriqueInfractions() {
  const session = useSession();
  const navigate = useNavigate();
  const [parametres, setParametres] = useSearchParams();
  const agent = session != null && peutControler(session.utilisateur);

  // Filtres lus dans l'adresse.
  const zoneId = parametres.get("zoneId") ?? "";
  const parkingId = parametres.get("parkingId") ?? "";
  const periode = parametres.get("periode") ?? PERIODE_PAR_DEFAUT;
  const motif = parametres.get("motif") ?? "";
  const plaque = parametres.get("plaque") ?? "";
  const { du, au } = useMemo(() => bornes(periode), [periode]);

  const [saisiePlaque, setSaisiePlaque] = useState(plaque);
  const [erreurPlaque, setErreurPlaque] = useState(null);
  const [zones, setZones] = useState(null);
  const [historique, setHistorique] = useState(null);
  const [page, setPage] = useState(0);
  const [chargementSuite, setChargementSuite] = useState(false);
  const [erreur, setErreur] = useState(null);

  // Regroupement par zone : dépend du parking et de la période.
  useEffect(() => {
    if (!agent) return undefined;
    let annule = false;
    setZones(null);
    fetchInfractionsParZone({ parkingId, du, au })
      .then((resultat) => !annule && setZones(resultat))
      .catch((echec) => !annule && setErreur(echec));
    return () => {
      annule = true;
    };
  }, [agent, parkingId, du, au]);

  // Liste : première page à chaque changement de filtre.
  useEffect(() => {
    if (!agent) return undefined;
    let annule = false;
    setHistorique(null);
    setPage(0);
    setErreur(null);
    fetchHistoriqueInfractions({ zoneId, parkingId, motif, du, au, plaque, page: 0, taille: TAILLE_PAGE })
      .then((resultat) => !annule && setHistorique(resultat))
      .catch((echec) => !annule && setErreur(echec));
    return () => {
      annule = true;
    };
  }, [agent, zoneId, parkingId, motif, du, au, plaque]);

  // Les parkings proposés dans le filtre viennent du regroupement par zone (chargé sans filtre de parking au départ).
  const parkings = useParkings(zones, parkingId);

  if (!session) return <Navigate to="/connexion" replace state={{ retour: ADRESSE_HISTORIQUE }} />;
  if (!agent) return <Navigate to={ADRESSE_CONTROLE} replace />;
  if (erreur?.code === "NON_AUTHENTIFIE") return <Navigate to="/connexion" replace state={{ retour: ADRESSE_HISTORIQUE }} />;

  function deconnecter() {
    seDeconnecter();
    navigate("/connexion", { replace: true });
  }

  /** Modifie un ou plusieurs filtres dans l'adresse (une valeur vide retire le filtre). */
  function filtrer(modifications) {
    const suivants = new URLSearchParams(parametres);
    Object.entries(modifications).forEach(([cle, valeur]) => {
      if (valeur === "" || valeur == null) suivants.delete(cle);
      else suivants.set(cle, valeur);
    });
    setParametres(suivants, { replace: true });
  }

  function chercherPlaque(evenement) {
    evenement.preventDefault();
    if (saisiePlaque.trim() === "") {
      setErreurPlaque(null);
      filtrer({ plaque: "" });
      return;
    }
    const normalisee = normaliserPlaque(saisiePlaque);
    if (!normalisee) {
      setErreurPlaque("Le format de la plaque est invalide : le format attendu est AA-123-AA.");
      return;
    }
    setErreurPlaque(null);
    setSaisiePlaque(normalisee);
    filtrer({ plaque: normalisee });
  }

  function afficherPlus() {
    const suivante = page + 1;
    setChargementSuite(true);
    fetchHistoriqueInfractions({ zoneId, parkingId, motif, du, au, plaque, page: suivante, taille: TAILLE_PAGE })
      .then((resultat) => {
        setHistorique((actuel) => ({ ...resultat, infractions: [...actuel.infractions, ...resultat.infractions] }));
        setPage(suivante);
      })
      .catch(setErreur)
      .finally(() => setChargementSuite(false));
  }

  const zoneChoisie = zones?.find((z) => String(z.zoneId) === zoneId);
  const totalPeriode = zones?.reduce((somme, z) => somme + z.total, 0);
  const libellePeriode = PERIODES.find((p) => p.cle === periode)?.libelle.toLowerCase() ?? "";

  return (
    <EcranStationnement large>
      <style>{STYLES_CONTROLE}</style>
      <style>{STYLES_HISTORIQUE}</style>
      <EnTeteAgent utilisateur={session.utilisateur} onDeconnecter={deconnecter} />
      <NavigationAgent actif="historique" />

      <div className="his-titre">
        <h1 className="ctl-titre">Historique des infractions</h1>
        <p className="ctl-texte">Infractions relevées par les agents, regroupées par zone de stationnement.</p>
      </div>

      <section className="sta-carte his-filtres" aria-label="Filtres">
        <label className="his-champ">
          <span>Parking</span>
          <select value={parkingId} onChange={(e) => filtrer({ parkingId: e.target.value, zoneId: "" })}>
            <option value="">Tous les parkings</option>
            {parkings.map((p) => (
              <option key={p.id} value={p.id}>
                {p.nom}
              </option>
            ))}
          </select>
        </label>
        <label className="his-champ">
          <span>Période</span>
          <select value={periode} onChange={(e) => filtrer({ periode: e.target.value })}>
            {PERIODES.map((p) => (
              <option key={p.cle} value={p.cle}>
                {p.libelle}
              </option>
            ))}
          </select>
        </label>
        <label className="his-champ">
          <span>Motif</span>
          <select value={motif} onChange={(e) => filtrer({ motif: e.target.value })}>
            <option value="">Tous les motifs</option>
            {Object.entries(MOTIFS).map(([cle, libelle]) => (
              <option key={cle} value={cle}>
                {libelle}
              </option>
            ))}
          </select>
        </label>
        <form className="his-champ" onSubmit={chercherPlaque} noValidate>
          <label htmlFor="his-plaque">Plaque</label>
          <div className="his-recherche">
            <input
              id="his-plaque"
              value={saisiePlaque}
              onChange={(e) => {
                setSaisiePlaque(e.target.value.toUpperCase());
                setErreurPlaque(null);
              }}
              placeholder="AA-123-AA"
              autoComplete="off"
              autoCapitalize="characters"
              spellCheck={false}
              maxLength={12}
              aria-invalid={erreurPlaque != null}
              aria-describedby={erreurPlaque ? "his-plaque-erreur" : undefined}
            />
            <button type="submit">Chercher</button>
          </div>
          {erreurPlaque && (
            <span id="his-plaque-erreur" role="alert" className="his-erreur-champ">
              {erreurPlaque}
            </span>
          )}
        </form>
      </section>

      {erreur && erreur.code !== "NON_AUTHENTIFIE" && (
        <p role="alert" className="ctl-erreur">
          {erreur.message}
        </p>
      )}

      <section aria-labelledby="his-zones-titre" className="his-section">
        <h2 id="his-zones-titre" className="his-sous-titre">
          Par zone <span>· {libellePeriode}</span>
        </h2>
        {!zones ? (
          <div className="his-zones">
            {[0, 1, 2].map((i) => (
              <div key={i} className="sta-squelette" style={{ height: 118, borderRadius: 14 }} />
            ))}
          </div>
        ) : (
          <div className="his-zones" role="group" aria-label="Filtrer par zone">
            <button
              type="button"
              className="his-zone his-zone--toutes"
              aria-pressed={zoneId === ""}
              onClick={() => filtrer({ zoneId: "" })}
            >
              <span className="his-zone-lieu">Toutes les zones</span>
              <strong className="his-zone-total">{totalPeriode}</strong>
              <span className="his-zone-detail">
                {totalPeriode === 0 ? "Aucune infraction" : totalPeriode === 1 ? "infraction" : "infractions"}
              </span>
            </button>
            {zones.map((zone) => (
              <CarteZone
                key={zone.zoneId}
                zone={zone}
                active={String(zone.zoneId) === zoneId}
                onChoisir={() => filtrer({ zoneId: String(zone.zoneId) === zoneId ? "" : zone.zoneId })}
              />
            ))}
          </div>
        )}
      </section>

      <section aria-labelledby="his-liste-titre" className="his-section">
        <h2 id="his-liste-titre" className="his-sous-titre">
          {zoneChoisie ? `Zone ${zoneChoisie.zone} · ${zoneChoisie.parking}` : "Toutes les zones"}
          {historique && (
            <span>
              {" "}
              · {historique.total} {historique.total > 1 ? "infractions" : "infraction"}
            </span>
          )}
        </h2>

        {!historique && !erreur && (
          <div role="status" aria-label="Chargement de l'historique" className="his-liste">
            {[0, 1, 2].map((i) => (
              <div key={i} className="sta-squelette" style={{ height: 76, borderRadius: 14 }} />
            ))}
          </div>
        )}

        {historique?.total === 0 && (
          <div className="sta-carte his-vide" role="status">
            <strong>Aucune infraction</strong>
            <span>Aucune infraction ne correspond à ces filtres. Élargissez la période ou retirez un filtre.</span>
          </div>
        )}

        {historique?.total > 0 && (
          <ul className="his-liste" aria-label="Infractions">
            {historique.infractions.map((infraction) => (
              <LigneInfraction key={infraction.id} infraction={infraction} />
            ))}
          </ul>
        )}

        {historique && historique.infractions.length < historique.total && (
          <button
            type="button"
            className="sta-bouton sta-bouton--secondaire"
            onClick={afficherPlus}
            disabled={chargementSuite}
          >
            {chargementSuite
              ? "Chargement…"
              : `Afficher plus (${historique.total - historique.infractions.length} restantes)`}
          </button>
        )}
      </section>
    </EcranStationnement>
  );
}

function CarteZone({ zone, active, onChoisir }) {
  const motifs = Object.entries(zone.parMotif ?? {}).sort((a, b) => b[1] - a[1]);
  return (
    <button type="button" className="his-zone" aria-pressed={active} onClick={onChoisir}>
      <span className="his-zone-lieu">
        Zone {zone.zone} · Niv. {zone.niveau}
        <small>{zone.parking}</small>
      </span>
      <strong className={zone.total === 0 ? "his-zone-total his-zone-total--nul" : "his-zone-total"}>{zone.total}</strong>
      {motifs.length > 0 ? (
        <span className="his-zone-detail">
          {motifs.map(([cle, nombre]) => `${nombre} ${MOTIFS[cle]?.toLowerCase() ?? cle}`).join(" · ")}
        </span>
      ) : (
        <span className="his-zone-detail">Aucune infraction</span>
      )}
      {zone.derniereInfraction && (
        <span className="his-zone-derniere">Dernière : {formatCourt.format(new Date(zone.derniereInfraction))}</span>
      )}
    </button>
  );
}

/** Photo de preuve de l'infraction, chargée seulement quand l'agent l'ouvre. */
function PhotoRepliable({ infractionId }) {
  const [ouverte, setOuverte] = useState(false);
  return (
    <>
      <button type="button" className="his-photo" onClick={() => setOuverte((o) => !o)} aria-expanded={ouverte}>
        {ouverte ? "Masquer la photo" : "Voir la photo"}
      </button>
      {ouverte && <PhotoPreuve infractionId={infractionId} />}
    </>
  );
}

function LigneInfraction({ infraction }) {
  const date = new Date(infraction.dateInfraction);
  return (
    <li className="his-ligne">
      <div className="his-ligne-quand">
        <strong>{formatHeure.format(date)}</strong>
        <span>{formatDate.format(date)}</span>
      </div>
      <div className="his-ligne-quoi">
        <span className="his-immat">{infraction.immatriculation}</span>
        <span className="his-motif">{MOTIFS[infraction.motif] ?? infraction.motif}</span>
        {infraction.commentaire && <span className="his-commentaire">{infraction.commentaire}</span>}
        {infraction.photo && <PhotoRepliable infractionId={infraction.id} />}
      </div>
      <div className="his-ligne-ou">
        <strong>
          Zone {infraction.zone}
          {infraction.place ? ` · Place ${infraction.place}` : ""}
        </strong>
        <span>{infraction.parking}</span>
        <span>
          {[NOMS_VEHICULES[infraction.typeVehicule], `Agent ${infraction.agent}`].filter(Boolean).join(" · ")}
        </span>
      </div>
      <div className="his-ligne-suite">
        <span className={`his-statut his-statut--${infraction.statut.toLowerCase()}`}>
          {STATUTS[infraction.statut] ?? infraction.statut}
        </span>
        {infraction.montant != null && <strong>{formatEuros(infraction.montant)}</strong>}
        <span className={`his-transmission his-transmission--${infraction.statutTransmission?.toLowerCase()}`}>
          {infraction.statutTransmission === "TRANSMISE"
            ? `Avis ${infraction.referenceExterne}`
            : TRANSMISSIONS[infraction.statutTransmission] ?? infraction.statutTransmission}
        </span>
      </div>
    </li>
  );
}

/**
 * Les parkings à proposer dans le filtre. Ils sont retenus la première fois que toutes les zones sont chargées :
 * une fois un parking choisi, le regroupement ne renvoie plus que ses zones, mais la liste des parkings reste complète.
 */
function useParkings(zones, parkingId) {
  const [parkings, setParkings] = useState([]);
  useEffect(() => {
    if (!zones || (parkingId && parkings.length > 0)) return;
    const vus = new Map();
    zones.forEach((z) => vus.set(z.parkingId, { id: z.parkingId, nom: z.parking }));
    setParkings((actuels) => {
      const tous = new Map(actuels.map((p) => [p.id, p]));
      vus.forEach((p, id) => tous.set(id, p));
      return [...tous.values()].sort((a, b) => a.nom.localeCompare(b.nom, "fr"));
    });
  }, [zones, parkingId, parkings.length]);
  return parkings;
}

const STYLES_HISTORIQUE = `
  .his-titre { display: flex; flex-direction: column; gap: 4px; }
  .his-section { display: flex; flex-direction: column; gap: 10px; }
  .his-sous-titre { margin: 4px 0 0; font-size: 16px; font-weight: 800; }
  .his-sous-titre span { color: ${theme.muted}; font-weight: 600; }

  .his-filtres { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; padding: 14px; }
  .his-champ { display: flex; flex-direction: column; gap: 6px; min-width: 0; margin: 0; }
  .his-champ > span, .his-champ > label { font-size: 12.5px; font-weight: 700; color: ${theme.muted}; }
  .his-champ select, .his-recherche input {
    width: 100%; min-width: 0; box-sizing: border-box; min-height: 44px; padding: 0 10px; border-radius: 10px;
    border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink}; font-family: inherit; font-size: 14px; font-weight: 600;
  }
  .his-champ:last-child { grid-column: 1 / -1; }
  .his-recherche { display: flex; gap: 8px; }
  .his-recherche input { flex: 1; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-weight: 700; letter-spacing: 0.04em; text-transform: uppercase; }
  .his-recherche input[aria-invalid="true"] { border-color: ${theme.danger}; }
  .his-recherche button {
    flex-shrink: 0; min-height: 44px; padding: 0 14px; border-radius: 10px; cursor: pointer;
    border: 1px solid ${theme.ink}; background: ${theme.ink}; color: #FFFFFF; font-family: inherit; font-size: 13.5px; font-weight: 700;
  }
  .his-champ select:focus-visible, .his-recherche input:focus-visible, .his-recherche button:focus-visible { outline: 3px solid ${theme.accent}; outline-offset: 1px; }
  .his-erreur-champ { font-size: 13px; font-weight: 600; color: #991B1B; }

  .his-zones { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .his-zone {
    display: flex; flex-direction: column; align-items: flex-start; gap: 4px; padding: 14px; min-width: 0;
    border-radius: 14px; border: 1px solid ${theme.border}; background: ${theme.surface}; color: ${theme.ink};
    font-family: inherit; text-align: left; cursor: pointer; box-shadow: 0 2px 8px rgba(18, 21, 28, 0.04);
    transition: border-color 0.15s ease, background 0.15s ease;
  }
  .his-zone:hover { border-color: ${theme.borderStrong}; }
  .his-zone:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .his-zone[aria-pressed="true"] { border: 2px solid ${theme.accent}; padding: 13px; background: #F2F7FE; }
  .his-zone-lieu { display: flex; flex-direction: column; gap: 1px; font-size: 13.5px; font-weight: 800; }
  .his-zone-lieu small { font-size: 12px; font-weight: 600; color: ${theme.muted}; overflow-wrap: anywhere; }
  .his-zone-total { font-size: 30px; font-weight: 800; line-height: 1.1; color: #B91C1C; font-variant-numeric: tabular-nums; }
  .his-zone-total--nul, .his-zone--toutes .his-zone-total { color: ${theme.ink}; }
  .his-zone-detail { font-size: 12.5px; color: ${theme.muted}; line-height: 1.35; }
  .his-zone-derniere { font-size: 12px; color: ${theme.mutedLight}; }

  .his-liste { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
  .his-ligne {
    display: grid; grid-template-columns: auto 1fr; gap: 6px 14px; padding: 14px;
    background: ${theme.surface}; border: 1px solid ${theme.border}; border-radius: 14px;
  }
  .his-ligne-quand { display: flex; flex-direction: column; gap: 2px; min-width: 64px; }
  .his-ligne-quand strong { font-size: 16px; font-weight: 800; font-variant-numeric: tabular-nums; }
  .his-ligne-quand span { font-size: 12px; color: ${theme.muted}; }
  .his-ligne-quoi { display: flex; flex-direction: column; align-items: flex-start; gap: 4px; min-width: 0; }
  .his-immat { padding: 3px 8px; border-radius: 6px; border: 1.5px solid ${theme.ink}; font: 800 14px ui-monospace, SFMono-Regular, Menlo, monospace; letter-spacing: 0.05em; }
  .his-motif { font-size: 14px; font-weight: 700; }
  .his-photo { align-self: flex-start; padding: 0; border: 0; background: none; color: ${theme.accent}; font: inherit; font-size: 13px; font-weight: 600; cursor: pointer; }
  .his-commentaire { font-size: 13px; color: ${theme.muted}; font-style: italic; overflow-wrap: anywhere; }
  .his-ligne-ou { grid-column: 2; display: flex; flex-direction: column; gap: 2px; font-size: 12.5px; color: ${theme.muted}; min-width: 0; }
  .his-ligne-ou strong { font-size: 13.5px; color: ${theme.ink}; }
  .his-ligne-suite { grid-column: 2; display: flex; align-items: center; gap: 10px; font-size: 14px; font-variant-numeric: tabular-nums; }
  .his-statut { padding: 3px 9px; border-radius: 999px; font-size: 12px; font-weight: 700; }
  .his-statut--emise { background: #FEF2F2; color: #991B1B; }
  .his-statut--payee { background: ${theme.successBg}; color: ${theme.successText}; }
  .his-statut--contestee { background: ${theme.warningBg}; color: ${theme.warningText}; }
  .his-statut--annulee { background: ${theme.chip}; color: ${theme.muted}; text-decoration: line-through; }
  .his-ligne-suite { flex-wrap: wrap; }
  .his-transmission { flex-basis: 100%; font-size: 12px; font-weight: 600; color: ${theme.muted}; font-variant-numeric: tabular-nums; }
  .his-transmission--en_attente, .his-transmission--echec { color: ${theme.warningText}; }
  .his-transmission--rejetee { color: #991B1B; }
  .his-vide { align-items: center; text-align: center; gap: 6px; }
  .his-vide span { font-size: 14px; color: ${theme.muted}; }

  @media (min-width: 900px) {
    .his-filtres { grid-template-columns: 1.2fr 1fr 1fr 1.3fr; align-items: start; }
    .his-champ:last-child { grid-column: auto; }
    .his-zones { grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); }
    .his-ligne { grid-template-columns: 90px minmax(0, 1.3fr) minmax(0, 1fr) auto; align-items: center; }
    .his-ligne-ou, .his-ligne-suite { grid-column: auto; }
    .his-ligne-suite { flex-direction: column; align-items: flex-end; gap: 6px; }
    .his-transmission { flex-basis: auto; text-align: right; }
  }
`;
