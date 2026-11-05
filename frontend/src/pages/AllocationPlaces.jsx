/**
 * Écran : Allocation des places aux employés (gestionnaire)
 * User Story : SCRUM-26 / US11 du Jira – Allouer les places aux employés (SCRUM-64 : interface gestionnaire)
 * Responsable : Guillaume Derville
 *
 * À ne pas confondre avec l'« US11 » du code et de la doc, qui est l'accueil de l'agent (AccueilAgent.jsx) :
 * ici, c'est l'US11 du Jira, l'allocation des places. Écran du gestionnaire : /allocations.
 *
 * - Un formulaire alloue une place à un employé pour une période : parking, zone et place (en cascade), employé,
 *   début et fin. Le serveur refuse une place hors service, déjà allouée sur la période, ou une période invalide ;
 *   son message est affiché tel quel. Après l'allocation, l'écran dit si l'employé a été prévenu.
 * - La liste des allocations (GET /api/allocations), de la plus récente à la plus ancienne, avec leur statut
 *   (à venir, en cours, terminée, révoquée). Elle se filtre par parking (dans l'adresse : ?parkingId=3) et par statut.
 * - « Révoquer » retire une allocation à venir ou en cours, après une confirmation sur place.
 *
 * Écran réservé aux gestionnaires : sans session il renvoie à la connexion, et un autre compte y lit que l'écran
 * ne lui est pas destiné. Les onglets en haut sont ceux de l'agent (NavigationAgent), plus « Allocations ».
 *
 * Limite : l'allocation n'est pas encore prise en compte par la disponibilité des places, la réservation et le paiement
 * (voir docs/allocation-places.md).
 */
import React, { useEffect, useState } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import {
  ErreurAllocation,
  STATUTS_ALLOCATION,
  STATUTS_PLACE,
  TYPES_PLACE,
  allouerPlace,
  fetchAllocations,
  fetchEmployes,
  fetchParkingsAllocation,
  fetchPlacesAllocation,
  fetchZonesAllocation,
  peutAllouer,
  revoquerAllocation,
} from "../allocations";
import NavigationAgent, { ADRESSE_ACCUEIL_AGENT, ADRESSE_ALLOCATIONS } from "../components/NavigationAgent";
import { EcranStationnement } from "../components/Stationnement";
import  GestionReglesModal from "./GestionReglesModal";
import { seDeconnecter, useSession } from "../session";
import { theme } from "../theme";
import { STYLES_CONTROLE } from "./ControleVerification";

const formatDateHeure = new Intl.DateTimeFormat("fr-FR", {
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
});

/** "20/10/2026 08:00" */
function afficher(date) {
  return formatDateHeure.format(new Date(date));
}

/** Date locale au format du champ « date et heure » et de l'API : AAAA-MM-JJTHH:MM. */
function dateLocale(date) {
  const deux = (n) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${deux(date.getMonth() + 1)}-${deux(date.getDate())}T${deux(date.getHours())}:${deux(date.getMinutes())}`;
}

/** Le message du premier problème du formulaire, ou null s'il est complet et cohérent (le serveur revérifie tout). */
function problemeDuFormulaire({ placeId, employeId, debut, fin }) {
  if (placeId === "") return "Choisissez la place à allouer : le parking, puis la zone, puis la place.";
  if (employeId === "") return "Choisissez l'employé à qui allouer la place.";
  if (debut === "" || fin === "") return "Indiquez le début et la fin de l'allocation.";
  if (new Date(fin) <= new Date(debut)) return "La fin de l'allocation doit être après son début.";
  if (new Date(fin) <= new Date()) return "La fin de l'allocation est déjà passée.";
  return null;
}

export default function AllocationPlaces() {
  const session = useSession();
  const navigate = useNavigate();
  const [parametres, setParametres] = useSearchParams();
  const gestionnaire = session != null && peutAllouer(session.utilisateur);

  // Filtres de la liste, lus dans l'adresse.
  const filtreParking = parametres.get("parkingId") ?? "";
  const filtreStatut = parametres.get("statut") ?? "";

  const [parkings, setParkings] = useState(null);
  const [employes, setEmployes] = useState(null);
  const [allocations, setAllocations] = useState(null);
  const [rechargement, setRechargement] = useState(0);
  const [erreur, setErreur] = useState(null);

  // Formulaire.
  const [parkingId, setParkingId] = useState("");
  const [zones, setZones] = useState([]);
  const [zoneId, setZoneId] = useState("");
  const [places, setPlaces] = useState([]);
  const [placeId, setPlaceId] = useState("");
  const [employeId, setEmployeId] = useState("");
  const [debut, setDebut] = useState(() => dateLocale(new Date()));
  const [fin, setFin] = useState("");
  const [problemeFormulaire, setProblemeFormulaire] = useState(null);
  const [envoiEnCours, setEnvoiEnCours] = useState(false);
  const [creee, setCreee] = useState(null);

  // Zone sélectionnée pour la gestion des règles d'accès (SCRUM-72)
  const [zoneRegles, setZoneRegles] = useState(null);

  // Révocation : l'allocation en attente de confirmation, celle en cours de révocation, le dernier résultat.
  const [aConfirmer, setAConfirmer] = useState(null);
  const [revocationEnCours, setRevocationEnCours] = useState(null);
  const [resultatRevocation, setResultatRevocation] = useState(null);

  // Parkings et employés du formulaire : chargés une fois.
  useEffect(() => {
    if (!gestionnaire) return undefined;
    let annule = false;
    Promise.all([fetchParkingsAllocation(), fetchEmployes()])
      .then(([lesParkings, lesEmployes]) => {
        if (annule) return;
        setParkings(lesParkings);
        setEmployes(lesEmployes);
      })
      .catch((echec) => !annule && setErreur(echec));
    return () => {
      annule = true;
    };
  }, [gestionnaire, rechargement === 0]);

  // La liste : rechargée à chaque changement de parking filtré, et après chaque allocation ou nouvel essai.
  useEffect(() => {
    if (!gestionnaire) return undefined;
    let annule = false;
    setAllocations(null);
    fetchAllocations({ parkingId: filtreParking })
      .then((resultat) => !annule && setAllocations(resultat))
      .catch((echec) => !annule && setErreur(echec));
    return () => {
      annule = true;
    };
  }, [gestionnaire, filtreParking, rechargement]);

  // Zones du parking choisi dans le formulaire.
  useEffect(() => {
    setZones([]);
    setZoneId("");
    if (!gestionnaire || parkingId === "") return undefined;
    let annule = false;
    fetchZonesAllocation(parkingId)
      .then((resultat) => !annule && setZones(resultat))
      .catch((echec) => !annule && setErreur(echec));
    return () => {
      annule = true;
    };
  }, [gestionnaire, parkingId]);

  // Places de la zone choisie dans le formulaire.
  useEffect(() => {
    setPlaces([]);
    setPlaceId("");
    if (!gestionnaire || zoneId === "") return undefined;
    let annule = false;
    fetchPlacesAllocation(zoneId)
      .then((resultat) => !annule && setPlaces(resultat))
      .catch((echec) => !annule && setErreur(echec));
    return () => {
      annule = true;
    };
  }, [gestionnaire, zoneId]);

  if (!session) return <Navigate to="/connexion" replace state={{ retour: ADRESSE_ALLOCATIONS }} />;
  if (erreur?.code === "NON_AUTHENTIFIE") return <Navigate to="/connexion" replace state={{ retour: ADRESSE_ALLOCATIONS }} />;
  const { utilisateur } = session;

  function deconnecter() {
    seDeconnecter();
    navigate("/connexion", { replace: true });
  }

  if (!gestionnaire || erreur?.code === "ACCES_REFUSE") {
    const agent = utilisateur.role === "AGENT";
    return (
      <EcranStationnement>
        <style>{STYLES_CONTROLE}</style>
        <section className="sta-carte" role="alert">
          <h1 className="ctl-titre">Écran réservé aux gestionnaires</h1>
          <p className="ctl-texte">
            L'allocation des places aux employés est réservée aux gestionnaires du parking. Votre compte n'a pas ce rôle.
          </p>
          <Link to={agent ? ADRESSE_ACCUEIL_AGENT : "/"} className="sta-bouton sta-bouton--secondaire">
            {agent ? "Retour à l'accueil de l'agent" : "Retour à la carte"}
          </Link>
        </section>
      </EcranStationnement>
    );
  }

  /** Modifie un filtre de la liste dans l'adresse (une valeur vide retire le filtre). */
  function filtrer(cle, valeur) {
    const suivants = new URLSearchParams(parametres);
    if (valeur === "") suivants.delete(cle);
    else suivants.set(cle, valeur);
    setParametres(suivants, { replace: true });
  }

  async function allouer(evenement) {
    evenement.preventDefault();
    setCreee(null);
    setResultatRevocation(null);
    const probleme = problemeDuFormulaire({ placeId, employeId, debut, fin });
    if (probleme) {
      setProblemeFormulaire(probleme);
      return;
    }
    setProblemeFormulaire(null);
    setEnvoiEnCours(true);
    try {
      const allocation = await allouerPlace({ placeId: Number(placeId), employeId: Number(employeId), debut, fin });
      setCreee(allocation);
      setPlaceId("");
      setRechargement((n) => n + 1);
    } catch (echec) {
      if (echec instanceof ErreurAllocation && echec.code === "NON_AUTHENTIFIE") setErreur(echec);
      else setProblemeFormulaire(echec.message);
    } finally {
      setEnvoiEnCours(false);
    }
  }

  async function revoquer(allocation) {
    setRevocationEnCours(allocation.id);
    setResultatRevocation(null);
    setCreee(null);
    try {
      const revoquee = await revoquerAllocation(allocation.id);
      setAllocations((actuelles) => actuelles.map((a) => (a.id === revoquee.id ? revoquee : a)));
      setAConfirmer(null);
      setResultatRevocation({ ok: true, message: `L'allocation de la place ${revoquee.place} à ${revoquee.employe} est révoquée.` });
    } catch (echec) {
      if (echec.code === "NON_AUTHENTIFIE") setErreur(echec);
      else {
        setAConfirmer(null);
        setResultatRevocation({ ok: false, message: echec.message });
        // L'état affiché n'est peut-être plus le bon (déjà révoquée ou terminée) : la liste est relue.
        setRechargement((n) => n + 1);
      }
    } finally {
      setRevocationEnCours(null);
    }
  }

  const visibles = allocations?.filter((a) => filtreStatut === "" || a.statut === filtreStatut);
  const erreurDeChargement = erreur && erreur.code !== "ACCES_REFUSE" ? erreur : null;

  return (
    <EcranStationnement large>
      <style>{STYLES_CONTROLE}</style>
      <style>{STYLES_ALLOCATIONS}</style>
      <header className="ctl-entete">
        <div>
          <strong>
            {utilisateur.prenom} {utilisateur.nom}
          </strong>
          <span>Gestionnaire · Park & See</span>
        </div>
        <button type="button" onClick={deconnecter}>
          Se déconnecter
        </button>
      </header>
      <NavigationAgent actif="allocations" />

      <div className="alo-titre">
        <h1 className="ctl-titre">Allocation des places</h1>
        <p className="ctl-texte">Attribuez des places du parking aux employés, pour une période donnée.</p>
      </div>

      {erreurDeChargement && (
        <div role="alert" className="ctl-erreur alo-erreur-chargement">
          <span>{erreurDeChargement.message}</span>
          <button
            type="button"
            className="sta-bouton sta-bouton--secondaire sta-bouton--compact"
            onClick={() => {
              setErreur(null);
              setRechargement((n) => n + 1);
            }}
          >
            Réessayer
          </button>
        </div>
      )}

      <div className="alo-colonnes">
        <form className="sta-carte alo-formulaire" onSubmit={allouer} noValidate aria-labelledby="alo-form-titre">
          <h2 id="alo-form-titre" className="alo-sous-titre">
            Allouer une place
          </h2>

          <label className="alo-champ">
            <span>Parking</span>
            <select value={parkingId} onChange={(e) => setParkingId(e.target.value)} disabled={!parkings}>
              <option value="">{parkings ? "Choisir un parking" : "Chargement…"}</option>
              {parkings?.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.nom}
                </option>
              ))}
            </select>
          </label>

          <div className="alo-deux">
            <label className="alo-champ">
              <span>Zone</span>
              <select value={zoneId} onChange={(e) => setZoneId(e.target.value)} disabled={parkingId === ""}>
                <option value="">{parkingId === "" ? "—" : "Choisir une zone"}</option>
                {zones.map((z) => (
                  <option key={z.id} value={z.id}>
                    Zone {z.code} · niveau {z.niveau}
                  </option>
                ))}
              </select>
              {/* BOUTON RÈGLES D'ACCÈS AJOUTÉ ICI */}
              {zoneId !== "" && (
                <button
                  type="button"
                  className="sta-bouton sta-bouton--secondaire sta-bouton--compact"
                  style={{ marginTop: '6px' }}
                  onClick={() => {
                    const zoneTrouvee = zones.find((z) => String(z.id) === String(zoneId));
                    setZoneRegles(zoneTrouvee || { id: Number(zoneId), code: `Zone ${zoneId}` });
                  }}
                >
                  Gérer les règles d'accès
                </button>
              )}
            </label>
            <label className="alo-champ">
              <span>Place</span>
              <select value={placeId} onChange={(e) => setPlaceId(e.target.value)} disabled={zoneId === ""}>
                <option value="">{zoneId === "" ? "—" : "Choisir une place"}</option>
                {places.map((p) => (
                  <option key={p.id} value={p.id} disabled={p.statut === "HORS_SERVICE"}>
                    {p.numero} · {TYPES_PLACE[p.type] ?? p.type} · {STATUTS_PLACE[p.statut] ?? p.statut}
                  </option>
                ))}
              </select>
            </label>
          </div>

          <label className="alo-champ">
            <span>Employé</span>
            <select value={employeId} onChange={(e) => setEmployeId(e.target.value)} disabled={!employes}>
              <option value="">{employes ? "Choisir un employé" : "Chargement…"}</option>
              {employes?.map((e) => (
                <option key={e.id} value={e.id}>
                  {e.prenom} {e.nom} · {e.email}
                </option>
              ))}
            </select>
          </label>

          <div className="alo-deux">
            <label className="alo-champ">
              <span>Début</span>
              <input type="datetime-local" value={debut} onChange={(e) => setDebut(e.target.value)} step="60" required />
            </label>
            <label className="alo-champ">
              <span>Fin</span>
              <input type="datetime-local" value={fin} min={debut} onChange={(e) => setFin(e.target.value)} step="60" required />
            </label>
          </div>

          {problemeFormulaire && (
            <p role="alert" className="ctl-erreur">
              {problemeFormulaire}
            </p>
          )}
          {creee && (
            <p role="status" className="alo-succes alo-apparition">
              <strong>
                Place {creee.place} allouée à {creee.employe}
              </strong>
              <span>
                Du {afficher(creee.debut)} au {afficher(creee.fin)} · {creee.parking}, zone {creee.zone}.
              </span>
              <span>
                {creee.notifieeLe
                  ? "L'employé a été prévenu par e-mail."
                  : "L'employé n'a pas pu être prévenu : informez-le directement."}
              </span>
            </p>
          )}

          <button type="submit" className="sta-bouton" disabled={envoiEnCours}>
            {envoiEnCours ? "Allocation en cours…" : "Allouer la place"}
          </button>
        </form>

        <section aria-labelledby="alo-liste-titre" className="alo-liste-section">
          <div className="alo-liste-tete">
            <h2 id="alo-liste-titre" className="alo-sous-titre">
              Allocations {visibles && <span>· {visibles.length}</span>}
            </h2>
            <div className="alo-filtres">
              <label className="alo-champ alo-champ--filtre">
                <span>Parking</span>
                <select value={filtreParking} onChange={(e) => filtrer("parkingId", e.target.value)}>
                  <option value="">Tous les parkings</option>
                  {parkings?.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.nom}
                    </option>
                  ))}
                </select>
              </label>
              <label className="alo-champ alo-champ--filtre">
                <span>Statut</span>
                <select value={filtreStatut} onChange={(e) => filtrer("statut", e.target.value)}>
                  <option value="">Tous les statuts</option>
                  {Object.entries(STATUTS_ALLOCATION).map(([cle, libelle]) => (
                    <option key={cle} value={cle}>
                      {libelle}
                    </option>
                  ))}
                </select>
              </label>
            </div>
          </div>

          {resultatRevocation && (
            <p role={resultatRevocation.ok ? "status" : "alert"} className={resultatRevocation.ok ? "alo-succes alo-apparition" : "ctl-erreur"}>
              {resultatRevocation.message}
            </p>
          )}

          {!visibles ? (
            <ul className="alo-liste" aria-busy="true">
              {[0, 1, 2].map((i) => (
                <li key={i} className="sta-squelette" style={{ height: 132, borderRadius: 14 }} />
              ))}
            </ul>
          ) : visibles.length === 0 ? (
            <div className="sta-carte alo-vide">
              <strong>Aucune allocation</strong>
              <span>
                {allocations.length === 0
                  ? "Allouez une première place avec le formulaire."
                  : "Aucune allocation ne correspond à ces filtres."}
              </span>
            </div>
          ) : (
            <ul className="alo-liste">
              {visibles.map((allocation) => (
                <LigneAllocation
                  key={allocation.id}
                  allocation={allocation}
                  enConfirmation={aConfirmer === allocation.id}
                  enCours={revocationEnCours === allocation.id}
                  onDemander={() => setAConfirmer(allocation.id)}
                  onAnnuler={() => setAConfirmer(null)}
                  onConfirmer={() => revoquer(allocation)}
                />
              ))}
            </ul>
          )}
        </section>
      </div>
      
      {/* Modal d'édition/création des règles d'accès par zone (SCRUM-72) */}
      {zoneRegles && (
        <GestionReglesModal
          zoneId={zoneRegles.id}
          zoneCode={zoneRegles.code}
          jetonAuth={session?.jeton}
          onClose={() => setZoneRegles(null)}
        />
      )}
    </EcranStationnement>
  );
}

/** Une allocation de la liste : la place, l'employé, la période, le statut, et la révocation en deux temps. */
function LigneAllocation({ allocation, enConfirmation, enCours, onDemander, onAnnuler, onConfirmer }) {
  const revocable = allocation.statut === "A_VENIR" || allocation.statut === "EN_COURS";
  const libelle = `la place ${allocation.place} de ${allocation.employe}`;
  return (
    <li className="sta-carte alo-ligne">
      <div className="alo-ligne-tete">
        <div className="alo-lieu">
          <strong>Place {allocation.place}</strong>
          <span>
            Zone {allocation.zone} · niveau {allocation.niveau} · {allocation.parking}
          </span>
        </div>
        <span className={`alo-badge alo-badge--${allocation.statut.toLowerCase()}`}>
          {STATUTS_ALLOCATION[allocation.statut] ?? allocation.statut}
        </span>
      </div>

      <dl className="alo-details">
        <div>
          <dt>Employé</dt>
          <dd>
            {allocation.employe} <span>{allocation.employeEmail}</span>
          </dd>
        </div>
        <div>
          <dt>Période</dt>
          <dd>
            Du {afficher(allocation.debut)} au {afficher(allocation.fin)}
          </dd>
        </div>
        <div>
          <dt>Suivi</dt>
          <dd>
            Allouée par {allocation.attribuePar} le {afficher(allocation.creeLe)}
            {allocation.revoqueeLe && <> · révoquée le {afficher(allocation.revoqueeLe)}</>}
            {!allocation.revoqueeLe && !allocation.notifieeLe && <> · employé non prévenu</>}
          </dd>
        </div>
      </dl>

      {revocable &&
        (enConfirmation ? (
          <div className="alo-confirmation alo-apparition" role="group" aria-label={`Confirmer la révocation de ${libelle}`}>
            <span>Révoquer cette allocation ? L'employé sera prévenu.</span>
            <div>
              <button
                type="button"
                className="sta-bouton sta-bouton--compact alo-danger"
                onClick={onConfirmer}
                disabled={enCours}
              >
                {enCours ? "Révocation…" : "Confirmer la révocation"}
              </button>
              <button type="button" className="sta-bouton sta-bouton--secondaire sta-bouton--compact" onClick={onAnnuler} disabled={enCours}>
                Garder
              </button>
            </div>
          </div>
        ) : (
          <div className="alo-actions">
            <button
              type="button"
              className="sta-bouton sta-bouton--secondaire sta-bouton--compact"
              onClick={onDemander}
              aria-label={`Révoquer l'allocation de ${libelle}`}
            >
              Révoquer
            </button>
          </div>
        ))}
    </li>
  );
}

const STYLES_ALLOCATIONS = `
  .alo-titre { display: flex; flex-direction: column; gap: 4px; }
  .alo-sous-titre { margin: 0; font-size: 17px; font-weight: 800; }
  .alo-sous-titre span { color: ${theme.muted}; font-weight: 600; }

  .alo-colonnes { display: flex; flex-direction: column; gap: 16px; }
  .alo-formulaire { gap: 14px; }
  .alo-liste-section { display: flex; flex-direction: column; gap: 12px; min-width: 0; }
  .alo-liste-tete { display: flex; flex-direction: column; gap: 10px; }
  .alo-filtres { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }

  .alo-champ { display: flex; flex-direction: column; gap: 6px; min-width: 0; }
  .alo-champ > span { font-size: 13px; font-weight: 700; color: ${theme.ink}; }
  .alo-champ select, .alo-champ input {
    width: 100%; box-sizing: border-box; min-height: 46px; padding: 0 12px; border-radius: 12px;
    border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink};
    font: 600 15px inherit; font-family: inherit;
  }
  .alo-champ select:disabled { background: ${theme.chip}; color: ${theme.mutedLight}; }
  .alo-champ select:focus-visible, .alo-champ input:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .alo-champ--filtre select { min-height: 44px; font-size: 14px; }
  .alo-deux { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }

  .alo-succes {
    margin: 0; padding: 12px 14px; border-radius: 12px; display: flex; flex-direction: column; gap: 4px;
    background: ${theme.successBg}; border: 1px solid #B7E1C1; color: ${theme.successText}; font-size: 14px; line-height: 1.4;
  }
  .alo-succes strong { font-size: 15px; font-weight: 800; }
  .alo-erreur-chargement { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }

  .alo-liste { margin: 0; padding: 0; list-style: none; display: flex; flex-direction: column; gap: 10px; }
  .alo-ligne { gap: 12px; padding: 16px; }
  .alo-ligne-tete { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
  .alo-lieu { min-width: 0; display: flex; flex-direction: column; gap: 2px; }
  .alo-lieu strong { font-size: 16px; font-weight: 800; }
  .alo-lieu span { font-size: 13px; color: ${theme.muted}; overflow-wrap: anywhere; }
  .alo-badge { flex-shrink: 0; padding: 4px 10px; border-radius: 999px; font-size: 12.5px; font-weight: 800; white-space: nowrap; }
  .alo-badge--a_venir { background: #E6F0FD; color: #14478F; }
  .alo-badge--en_cours { background: ${theme.successBg}; color: ${theme.successText}; }
  .alo-badge--terminee { background: ${theme.chip}; color: ${theme.muted}; }
  .alo-badge--revoquee { background: #FEF2F2; color: #991B1B; }

  .alo-details { margin: 0; display: flex; flex-direction: column; gap: 8px; }
  .alo-details > div { display: flex; flex-direction: column; gap: 1px; }
  .alo-details dt { font-size: 12px; font-weight: 700; color: ${theme.muted}; text-transform: uppercase; letter-spacing: 0.03em; }
  .alo-details dd { margin: 0; font-size: 14px; line-height: 1.4; overflow-wrap: anywhere; }
  .alo-details dd span { color: ${theme.muted}; }

  .alo-actions { display: flex; justify-content: flex-end; }
  .alo-confirmation { display: flex; flex-direction: column; gap: 10px; padding: 12px 14px; border-radius: 12px; background: ${theme.warningBg}; border: 1px solid ${theme.warningBorder}; color: ${theme.warningText}; font-size: 14px; font-weight: 600; }
  .alo-confirmation div { display: flex; gap: 8px; flex-wrap: wrap; }
  .alo-danger { background: #B91C1C; border-color: #B91C1C; }
  .alo-vide { align-items: center; text-align: center; gap: 4px; color: ${theme.muted}; font-size: 14px; }
  .alo-vide strong { color: ${theme.ink}; font-size: 16px; }
  .alo-apparition { animation: sta-apparition 0.2s ease-out; }

  @media (min-width: 900px) {
    .alo-colonnes { display: grid; grid-template-columns: minmax(340px, 420px) minmax(0, 1fr); gap: 24px; align-items: start; }
    .alo-formulaire { position: sticky; top: 16px; }
    .alo-liste-tete { flex-direction: row; align-items: flex-end; justify-content: space-between; }
    .alo-filtres { width: min(100%, 440px); }
    .alo-details { display: grid; grid-template-columns: 1fr 1fr; gap: 8px 16px; }
    .alo-details > div:last-child { grid-column: 1 / -1; }
  }
  @media (prefers-reduced-motion: reduce) {
    .alo-apparition { animation: none; }
  }
`;
