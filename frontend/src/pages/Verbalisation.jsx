/**
 * Écran : Verbalisation d'un véhicule (agent)
 * User Story : US13 – Verbaliser un conducteur
 * Responsable : Daniel Murugarajah
 *
 * Ouvert depuis le résultat d'un contrôle (« Verbaliser ce véhicule » : /verbalisation?plaque=EF-456-GH&motif=...)
 * ou depuis le bouton « Verbaliser » de l'accueil de l'agent (plaque saisie ou à saisir, par exemple pour un
 * stationnement gênant).
 *
 * 1. Saisie : la plaque est contrôlée (GET /api/controle/verifier) pour proposer les seuls motifs possibles :
 *    un véhicule en règle ne peut pas être verbalisé pour dépassement de temps ou absence de paiement, mais il peut
 *    l'être pour stationnement gênant. L'écran signale aussi une infraction déjà relevée aujourd'hui.
 *    Le lieu est celui du stationnement du véhicule ; sans stationnement, l'agent choisit parking, zone et place.
 * 2. Récapitulatif : plaque, motif, lieu, montant de l'amende (fixé par le serveur, GET /api/infractions/bareme).
 *    « Valider et transmettre » envoie POST /api/infractions : l'infraction est enregistrée puis transmise à l'API
 *    de verbalisation à distance, et l'écran VerbalisationResultat.jsx affiche le résultat.
 */
import React, { useEffect, useMemo, useState } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import { fetchParkings, fetchPlaces, fetchZones } from "../api";
import NavigationAgent, { ADRESSE_HISTORIQUE, ADRESSE_VERBALISATION } from "../components/NavigationAgent";
import { EcranStationnement, formatEuros, formatHeure } from "../components/Stationnement";
import { normaliserPlaque, peutControler, verifierPlaque } from "../controle";
import { envoyerPhoto, fetchBareme, fetchHistoriqueInfractions, MOTIFS, verbaliser } from "../infractions";
import { seDeconnecter, useSession } from "../session";
import { theme } from "../theme";
import { EnTeteAgent, STYLES_CONTROLE } from "./ControleVerification";

const COMMENTAIRE_MAX = 500;
/** Même délai que le serveur (VerbalisationService) : pas deux verbalisations pour le même motif en 30 minutes. */
const DELAI_DOUBLON_MINUTES = 30;
const NOMS_VEHICULES = { VOITURE: "Voiture", MOTO: "Moto", UTILITAIRE: "Utilitaire" };

/** Aide affichée sous chaque motif. */
const AIDES = {
  STATIONNEMENT_EXPIRE: "Le stationnement payé a dépassé son heure de fin.",
  AUCUN_STATIONNEMENT: "Aucun paiement ni réservation pour ce véhicule.",
  STATIONNEMENT_GENANT: "Hors emplacement, allée de circulation, issue ou accès bloqué.",
  PLACE_NON_AUTORISEE: "Place PMR, de recharge ou moto occupée sans y avoir droit.",
  AUTRE: "À préciser dans le commentaire.",
};

/** Jour local au format AAAA-MM-JJ. */
function aujourdhui() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

/**
 * Les motifs que la situation du véhicule permet : { MOTIF: raison } pour ceux qui sont exclus.
 * Mêmes règles que le serveur (VerbalisationService).
 */
function motifsExclus(controle, vehiculeInconnu) {
  if (controle?.statut === "EN_REGLE") {
    const raison = `Stationnement payé jusqu'à ${formatHeure(controle.finPrevue)}.`;
    return { STATIONNEMENT_EXPIRE: raison, AUCUN_STATIONNEMENT: raison };
  }
  if (controle?.motif === "STATIONNEMENT_EXPIRE") {
    return { AUCUN_STATIONNEMENT: "Le véhicule a un stationnement expiré : choisissez « Dépassement de temps »." };
  }
  if (controle?.motif === "AUCUN_STATIONNEMENT" || vehiculeInconnu) {
    return { STATIONNEMENT_EXPIRE: "Ce véhicule n'a pas de stationnement expiré." };
  }
  return {};
}

/**
 * Les motifs déjà verbalisés pour ce véhicule (infractions du jour non annulées), comme le serveur les refuse :
 * un dépassement de temps une seule fois, les autres motifs pas deux fois en 30 minutes.
 */
function motifsDejaVerbalises(infractions) {
  const exclus = {};
  const limite = Date.now() - DELAI_DOUBLON_MINUTES * 60 * 1000;
  infractions
    .filter((i) => i.statut !== "ANNULEE")
    .forEach((i) => {
      if (i.motif === "STATIONNEMENT_EXPIRE" || new Date(i.dateInfraction).getTime() > limite) {
        exclus[i.motif] = `Déjà verbalisé à ${formatHeure(i.dateInfraction)}.`;
      }
    });
  return exclus;
}

export default function Verbalisation() {
  const session = useSession();
  const navigate = useNavigate();
  const [parametres, setParametres] = useSearchParams();
  const agent = session != null && peutControler(session.utilisateur);
  const plaque = normaliserPlaque(parametres.get("plaque") ?? "");

  const [saisiePlaque, setSaisiePlaque] = useState(plaque ?? "");
  const [erreurPlaque, setErreurPlaque] = useState(null);
  const [controle, setControle] = useState(null);
  const [vehiculeInconnu, setVehiculeInconnu] = useState(false);
  const [chargementControle, setChargementControle] = useState(false);
  const [dejaRelevees, setDejaRelevees] = useState([]);
  const [bareme, setBareme] = useState({});

  const [motif, setMotif] = useState(parametres.get("motif") ?? "");
  const [autreLieu, setAutreLieu] = useState(false);
  const [lieu, setLieu] = useState({ parkingId: "", zoneId: "", placeId: "" });
  const [commentaire, setCommentaire] = useState("");
  /** Photo de preuve prise par l'agent (facultative) et son aperçu. */
  const [photo, setPhoto] = useState(null);
  const [apercu, setApercu] = useState(null);
  useEffect(() => {
    if (!photo) return undefined;
    const url = URL.createObjectURL(photo);
    setApercu(url);
    return () => URL.revokeObjectURL(url);
  }, [photo]);
  const [etape, setEtape] = useState("saisie");
  const [envoi, setEnvoi] = useState(false);
  const [erreur, setErreur] = useState(null);

  // Barème des amendes, une fois.
  useEffect(() => {
    if (!agent) return;
    fetchBareme()
      .then((lignes) => setBareme(Object.fromEntries(lignes.map((l) => [l.motif, l.montant]))))
      .catch(() => setBareme({}));
  }, [agent]);

  // Contrôle de la plaque et infractions déjà relevées aujourd'hui.
  useEffect(() => {
    if (!agent || !plaque) return undefined;
    let annule = false;
    setControle(null);
    setVehiculeInconnu(false);
    setDejaRelevees([]);
    setErreur(null);
    setEtape("saisie");
    setChargementControle(true);
    verifierPlaque(plaque)
      .then((resultat) => !annule && setControle(resultat))
      .catch((echec) => {
        if (annule) return;
        if (echec.code === "VEHICULE_INCONNU") setVehiculeInconnu(true);
        else setErreur(echec);
      })
      .finally(() => !annule && setChargementControle(false));
    fetchHistoriqueInfractions({ plaque, du: aujourdhui(), taille: 5 })
      .then((page) => !annule && setDejaRelevees(page.infractions))
      .catch(() => {});
    return () => {
      annule = true;
    };
  }, [agent, plaque]);

  const exclus = useMemo(
    () => ({ ...motifsExclus(controle, vehiculeInconnu), ...motifsDejaVerbalises(dejaRelevees) }),
    [controle, vehiculeInconnu, dejaRelevees]
  );

  // Motif proposé : celui du contrôle, s'il est possible ; un motif devenu impossible est retiré.
  useEffect(() => {
    if (motif && exclus[motif]) setMotif("");
    else if (!motif && controle?.statut === "EN_INFRACTION" && controle.motif && !exclus[controle.motif]) {
      setMotif(controle.motif);
    }
  }, [exclus, controle]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!session) return <Navigate to="/connexion" replace state={{ retour: ADRESSE_VERBALISATION }} />;
  if (!agent) return <Navigate to="/controle-verification" replace />;

  function deconnecter() {
    seDeconnecter();
    navigate("/connexion", { replace: true });
  }

  function choisirPlaque(evenement) {
    evenement.preventDefault();
    const normalisee = normaliserPlaque(saisiePlaque);
    if (!normalisee) {
      setErreurPlaque(
        saisiePlaque.trim() === ""
          ? "Saisissez la plaque d'immatriculation du véhicule."
          : "Le format de la plaque est invalide : le format attendu est AA-123-AA."
      );
      return;
    }
    setErreurPlaque(null);
    setSaisiePlaque(normalisee);
    setMotif("");
    setAutreLieu(false);
    setLieu({ parkingId: "", zoneId: "", placeId: "" });
    setParametres({ plaque: normalisee }, { replace: true });
  }

  // Lieu : celui du stationnement contrôlé, sauf si l'agent en indique un autre.
  const lieuDuStationnement = controle?.place ? controle : null;
  const lieuManuel = !lieuDuStationnement || autreLieu;
  const lieuComplet = !lieuManuel || lieu.zoneId !== "";
  const commentaireRequis = motif === "AUTRE";
  const pret =
    plaque && !chargementControle && motif && !exclus[motif] && lieuComplet && (!commentaireRequis || commentaire.trim() !== "");

  async function valider() {
    setEnvoi(true);
    setErreur(null);
    try {
      const infraction = await verbaliser({
        plaque,
        motif,
        zoneId: lieuManuel && lieu.zoneId ? Number(lieu.zoneId) : undefined,
        placeId: lieuManuel && lieu.placeId ? Number(lieu.placeId) : undefined,
        commentaire: commentaire.trim() || undefined,
      });
      // La photo part après l'infraction : un échec d'envoi de la photo n'annule pas la verbalisation.
      let photoEchec = false;
      if (photo) await envoyerPhoto(infraction.id, photo).catch(() => (photoEchec = true));
      navigate(`/verbalisation-resultat?id=${infraction.id}`, { replace: true, state: { photoEchec } });
    } catch (echec) {
      setErreur(echec);
      setEtape("saisie");
      if (echec.code === "NON_AUTHENTIFIE") navigate("/connexion", { replace: true, state: { retour: ADRESSE_VERBALISATION } });
    } finally {
      setEnvoi(false);
    }
  }

  return (
    <EcranStationnement>
      <style>{STYLES_CONTROLE}</style>
      <style>{STYLES_VERBALISATION}</style>
      <EnTeteAgent utilisateur={session.utilisateur} onDeconnecter={deconnecter} />
      <NavigationAgent actif="verbalisation" />

      <div>
        <h1 className="ctl-titre">{etape === "confirmation" ? "Vérifier avant de valider" : "Verbaliser un véhicule"}</h1>
        <p className="ctl-texte">
          {etape === "confirmation"
            ? "L'infraction sera enregistrée puis transmise au service de verbalisation à distance."
            : "Relevez l'infraction : elle est enregistrée puis transmise au service de verbalisation à distance."}
        </p>
      </div>

      {erreur && (
        <div role="alert" className="ctl-erreur">
          {erreur.message}
          {erreur.code === "DEJA_VERBALISE" && (
            <>
              {" "}
              <Link to={`${ADRESSE_HISTORIQUE}?plaque=${plaque}&periode=jour`}>Voir l'historique</Link>
            </>
          )}
        </div>
      )}

      {etape === "saisie" && (
        <>
          <form className="sta-carte vrb-bloc" onSubmit={choisirPlaque} noValidate>
            <label htmlFor="vrb-plaque" className="vrb-etiquette">
              1. Plaque d'immatriculation
            </label>
            <div className="vrb-ligne">
              <input
                id="vrb-plaque"
                className="ctl-plaque vrb-plaque"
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
                aria-describedby={erreurPlaque ? "vrb-plaque-erreur" : undefined}
                autoFocus={!plaque}
              />
              <button type="submit" className="vrb-bouton-plaque">
                Vérifier
              </button>
            </div>
            {erreurPlaque && (
              <p id="vrb-plaque-erreur" role="alert" className="ctl-erreur">
                {erreurPlaque}
              </p>
            )}
            {plaque && <SituationVehicule controle={controle} inconnu={vehiculeInconnu} chargement={chargementControle} />}
            {dejaRelevees.length > 0 && (
              <p className="ctl-note" role="status">
                Déjà verbalisé aujourd'hui :{" "}
                {dejaRelevees.map((i) => `${MOTIFS[i.motif]?.toLowerCase() ?? i.motif} à ${formatHeure(i.dateInfraction)}`).join(", ")}.
              </p>
            )}
          </form>

          {plaque && !chargementControle && (
            <>
              <div className="sta-carte vrb-bloc" role="radiogroup" aria-labelledby="vrb-titre-motif">
                <h2 id="vrb-titre-motif" className="vrb-etiquette">
                  2. Motif de l'infraction
                </h2>
                <div className="vrb-motifs">
                  {Object.entries(MOTIFS).map(([cle, libelle]) => {
                    const raison = exclus[cle];
                    return (
                      <label key={cle} className={`vrb-motif${raison ? " vrb-motif--exclu" : ""}`}>
                        <input
                          type="radio"
                          name="motif"
                          value={cle}
                          checked={motif === cle}
                          disabled={Boolean(raison)}
                          onChange={() => setMotif(cle)}
                        />
                        <span className="vrb-motif-texte">
                          <strong>{libelle}</strong>
                          <span>{raison ?? AIDES[cle]}</span>
                        </span>
                        {bareme[cle] != null && <span className="vrb-montant">{formatEuros(bareme[cle])}</span>}
                      </label>
                    );
                  })}
                </div>
              </div>

              <div className="sta-carte vrb-bloc" role="group" aria-labelledby="vrb-titre-lieu">
                <h2 id="vrb-titre-lieu" className="vrb-etiquette">
                  3. Lieu
                </h2>
                {lieuDuStationnement && (
                  <>
                    <div className="sta-ligne">
                      {autreLieu ? "Stationnement payé" : "Lieu du stationnement"}
                      <strong>
                        {lieuDuStationnement.parking} · Zone {lieuDuStationnement.zone} · Place {lieuDuStationnement.place}
                      </strong>
                    </div>
                    <label className="vrb-case">
                      <input type="checkbox" checked={autreLieu} onChange={(e) => setAutreLieu(e.target.checked)} />
                      Le véhicule est garé ailleurs
                    </label>
                  </>
                )}
                {lieuManuel && <ChoixLieu lieu={lieu} onChange={setLieu} />}
              </div>

              <div className="sta-carte vrb-bloc">
                <label htmlFor="vrb-commentaire" className="vrb-etiquette">
                  4. Commentaire {commentaireRequis ? "(obligatoire)" : "(facultatif)"}
                </label>
                <textarea
                  id="vrb-commentaire"
                  className="vrb-commentaire"
                  value={commentaire}
                  maxLength={COMMENTAIRE_MAX}
                  rows={3}
                  onChange={(e) => setCommentaire(e.target.value)}
                  placeholder="Ex. : véhicule garé devant la sortie de secours"
                />
                <span className="vrb-compteur">
                  {commentaire.length} / {COMMENTAIRE_MAX}
                </span>
              </div>

              <div className="sta-carte vrb-bloc">
                <label htmlFor="vrb-photo" className="vrb-etiquette">
                  5. Photo du véhicule (preuve)
                </label>
                {apercu && <img src={apercu} alt="Aperçu de la photo" style={{ width: "100%", maxHeight: 220, objectFit: "cover", borderRadius: 8 }} />}
                <input
                  id="vrb-photo"
                  type="file"
                  accept="image/*"
                  capture="environment"
                  onChange={(e) => setPhoto(e.target.files?.[0] ?? null)}
                />
                {photo && (
                  <button type="button" className="sta-bouton sta-bouton--secondaire sta-bouton--compact" onClick={() => { setPhoto(null); setApercu(null); }}>
                    Retirer la photo
                  </button>
                )}
              </div>

              <button type="button" className="sta-bouton" disabled={!pret} onClick={() => setEtape("confirmation")}>
                Vérifier la verbalisation
              </button>
            </>
          )}
        </>
      )}

      {etape === "confirmation" && (
        <>
          <section className="sta-carte" aria-label="Récapitulatif de l'infraction">
            <div className="sta-lignes">
              <div className="sta-ligne">
                Véhicule <strong className="vrb-immat">{plaque}</strong>
              </div>
              <div className="sta-ligne">
                Motif <strong>{MOTIFS[motif]}</strong>
              </div>
              <div className="sta-ligne">
                Lieu <strong>{lieuManuel ? lieu.libelle : `${lieuDuStationnement.parking} · Zone ${lieuDuStationnement.zone} · Place ${lieuDuStationnement.place}`}</strong>
              </div>
              {commentaire.trim() && (
                <div className="sta-ligne">
                  Commentaire <strong>{commentaire.trim()}</strong>
                </div>
              )}
              <div className="sta-ligne">
                Photo <strong>{photo ? "Jointe" : "Aucune"}</strong>
              </div>
              <div className="sta-ligne">
                Agent <strong>{session.utilisateur.prenom} {session.utilisateur.nom}</strong>
              </div>
              <div className="sta-ligne">
                Montant de l'amende <strong className="vrb-total">{bareme[motif] != null ? formatEuros(bareme[motif]) : "Fixé par le serveur"}</strong>
              </div>
            </div>
          </section>
          <p className="sta-note">L'heure du constat est celle de la validation.</p>
          <button type="button" className="sta-bouton vrb-valider" onClick={valider} disabled={envoi}>
            {envoi ? "Enregistrement et transmission…" : "Valider et transmettre"}
          </button>
          <button type="button" className="sta-bouton sta-bouton--secondaire" onClick={() => setEtape("saisie")} disabled={envoi}>
            Modifier
          </button>
        </>
      )}
    </EcranStationnement>
  );
}

/** Ce que le contrôle dit du véhicule : en règle, stationnement expiré, sans stationnement, ou inconnu. */
function SituationVehicule({ controle, inconnu, chargement }) {
  if (chargement) return <div role="status" aria-label="Contrôle de la plaque" className="sta-squelette" style={{ height: 52 }} />;
  if (inconnu) {
    return (
      <p className="vrb-situation vrb-situation--neutre">
        Véhicule inconnu de l'application : aucun stationnement payé. Indiquez le lieu ci-dessous.
      </p>
    );
  }
  if (!controle) return null;
  const enRegle = controle.statut === "EN_REGLE";
  return (
    <p className={`vrb-situation ${enRegle ? "vrb-situation--regle" : "vrb-situation--infraction"}`}>
      <strong>{enRegle ? "En règle" : "En infraction"}</strong>
      {" · "}
      {NOMS_VEHICULES[controle.typeVehicule] ?? controle.typeVehicule}
      {" · "}
      {enRegle ? `payé jusqu'à ${formatHeure(controle.finPrevue)}` : controle.messageMotif}
    </p>
  );
}

/** Parking, zone (obligatoire) et place (facultative) quand le lieu n'est pas celui d'un stationnement. */
function ChoixLieu({ lieu, onChange }) {
  const [parkings, setParkings] = useState([]);
  const [zones, setZones] = useState([]);
  const [places, setPlaces] = useState([]);

  useEffect(() => {
    fetchParkings().then(setParkings).catch(() => setParkings([]));
  }, []);
  useEffect(() => {
    setZones([]);
    if (lieu.parkingId) fetchZones(lieu.parkingId).then(setZones).catch(() => setZones([]));
  }, [lieu.parkingId]);
  useEffect(() => {
    setPlaces([]);
    if (lieu.zoneId) fetchPlaces(lieu.zoneId).then(setPlaces).catch(() => setPlaces([]));
  }, [lieu.zoneId]);

  /** Met à jour le choix et son libellé (affiché dans le récapitulatif). */
  function choisir(modifs) {
    const suivant = { ...lieu, ...modifs };
    const parking = parkings.find((p) => String(p.id) === String(suivant.parkingId));
    const zone = zones.find((z) => String(z.id) === String(suivant.zoneId));
    const place = places.find((p) => String(p.id) === String(suivant.placeId));
    suivant.libelle = [parking?.nom, zone && `Zone ${zone.code}`, place && `Place ${place.numero}`].filter(Boolean).join(" · ");
    onChange(suivant);
  }

  return (
    <div className="vrb-lieu">
      <label className="vrb-champ">
        <span>Parking</span>
        <select value={lieu.parkingId} onChange={(e) => choisir({ parkingId: e.target.value, zoneId: "", placeId: "" })}>
          <option value="">Choisir le parking</option>
          {parkings.map((p) => (
            <option key={p.id} value={p.id}>
              {p.nom}
            </option>
          ))}
        </select>
      </label>
      <label className="vrb-champ">
        <span>Zone</span>
        <select
          value={lieu.zoneId}
          disabled={!lieu.parkingId}
          onChange={(e) => choisir({ zoneId: e.target.value, placeId: "" })}
        >
          <option value="">Choisir la zone</option>
          {zones.map((z) => (
            <option key={z.id} value={z.id}>
              Zone {z.code} · niveau {z.niveau}
            </option>
          ))}
        </select>
      </label>
      <label className="vrb-champ">
        <span>Place (facultatif)</span>
        <select value={lieu.placeId} disabled={!lieu.zoneId} onChange={(e) => choisir({ placeId: e.target.value })}>
          <option value="">Hors emplacement / inconnue</option>
          {places.map((p) => (
            <option key={p.id} value={p.id}>
              {p.numero}
            </option>
          ))}
        </select>
      </label>
    </div>
  );
}

const STYLES_VERBALISATION = `
  .vrb-bloc { gap: 12px; margin: 0; min-width: 0; }
  .vrb-etiquette { margin: 0; padding: 0; font-size: 15px; font-weight: 800; color: ${theme.ink}; }
  .vrb-ligne { display: flex; gap: 8px; }
  .vrb-plaque { flex: 1; min-width: 0; min-height: 60px; padding: 0 6px; font-size: 22px; letter-spacing: 0.03em; }
  .vrb-bouton-plaque {
    flex-shrink: 0; cursor: pointer; padding: 0 14px; border-radius: 14px; border: 2px solid ${theme.ink};
    background: ${theme.ink}; color: #FFFFFF; font-family: inherit; font-size: 14px; font-weight: 700;
  }
  .vrb-bouton-plaque:focus-visible { outline: 3px solid ${theme.accent}; outline-offset: 2px; }
  .vrb-situation { margin: 0; padding: 12px 14px; border-radius: 12px; font-size: 14px; line-height: 1.4; }
  .vrb-situation--regle { background: ${theme.successBg}; color: ${theme.successText}; }
  .vrb-situation--infraction { background: #FEF2F2; color: #991B1B; }
  .vrb-situation--neutre { background: ${theme.chip}; color: ${theme.ink}; }

  .vrb-motifs { display: flex; flex-direction: column; gap: 8px; }
  .vrb-motif {
    display: flex; align-items: center; gap: 12px; padding: 12px 14px; min-height: 44px; cursor: pointer;
    border: 1px solid ${theme.borderStrong}; border-radius: 12px; background: ${theme.surface};
  }
  .vrb-motif:has(input:checked) { border: 2px solid ${theme.accent}; padding: 11px 13px; background: #F2F7FE; }
  .vrb-motif:has(input:focus-visible) { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .vrb-motif input { width: 20px; height: 20px; flex-shrink: 0; accent-color: ${theme.accent}; margin: 0; }
  .vrb-motif-texte { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
  .vrb-motif-texte strong { font-size: 15px; }
  .vrb-motif-texte span { font-size: 13px; color: ${theme.muted}; line-height: 1.35; }
  .vrb-motif--exclu { cursor: not-allowed; background: ${theme.chip}; border-color: ${theme.border}; }
  .vrb-motif--exclu strong { color: ${theme.mutedLight}; }
  .vrb-montant { flex-shrink: 0; font-size: 14px; font-weight: 800; font-variant-numeric: tabular-nums; }
  .vrb-motif--exclu .vrb-montant { color: ${theme.mutedLight}; }

  .vrb-case { display: flex; align-items: center; gap: 10px; min-height: 44px; font-size: 14px; font-weight: 600; cursor: pointer; }
  .vrb-case input { width: 20px; height: 20px; accent-color: ${theme.accent}; margin: 0; }
  .vrb-lieu { display: flex; flex-direction: column; gap: 10px; }
  .vrb-champ { display: flex; flex-direction: column; gap: 6px; }
  .vrb-champ span { font-size: 12.5px; font-weight: 700; color: ${theme.muted}; }
  .vrb-champ select, .vrb-commentaire {
    width: 100%; box-sizing: border-box; min-height: 44px; padding: 0 10px; border-radius: 10px;
    border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink};
    font-family: inherit; font-size: 15px; font-weight: 600;
  }
  .vrb-champ select:disabled { background: ${theme.chip}; color: ${theme.mutedLight}; }
  .vrb-commentaire { padding: 10px; font-weight: 500; resize: vertical; line-height: 1.4; }
  .vrb-champ select:focus-visible, .vrb-commentaire:focus-visible { outline: 3px solid ${theme.accent}; outline-offset: 1px; }
  .vrb-compteur { align-self: flex-end; font-size: 12px; color: ${theme.muted}; font-variant-numeric: tabular-nums; }

  .vrb-immat { padding: 2px 8px; border-radius: 6px; border: 1.5px solid ${theme.ink}; font: 800 15px ui-monospace, SFMono-Regular, Menlo, monospace; letter-spacing: 0.05em; }
  .vrb-total { font-size: 18px; }
  .vrb-valider { background: #B91C1C; border-color: #B91C1C; }
  .ctl-erreur a { color: #991B1B; font-weight: 800; }
`;
