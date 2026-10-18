/**
 * Écran : Accueil de l'agent (tableau de bord)
 * User Story : US11 – Suivre l'occupation en temps réel (et résumé des US10, US13, US14)
 * Responsable : Daniel Murugarajah
 *
 * Premier écran de l'agent après sa connexion : /agent. Une seule requête, GET /api/agent/tableau-de-bord,
 * rafraîchie toutes les 30 secondes (et au retour sur l'onglet) :
 * - Contrôler ou verbaliser : une seule saisie de plaque, puis « Vérifier » (résultat du contrôle, US10) ou
 *   « Verbaliser » (US13, par exemple un stationnement gênant sans contrôle préalable ; plaque facultative).
 * - Ma journée : infractions relevées depuis minuit, montant total, infractions de l'équipe, et les envois au
 *   service de verbalisation à distance à reprendre (en attente, en échec ou refusés).
 * - À contrôler : les véhicules dont le stationnement a expiré et qui ne sont pas encore verbalisés, du plus ancien
 *   dépassement au plus récent, avec « Contrôler » et « Verbaliser ».
 * - Occupation : pour chaque parking puis chaque zone, les places occupées sur le total et les places libres.
 */
import React, { useCallback, useEffect, useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import NavigationAgent, { ADRESSE_ACCUEIL_AGENT, ADRESSE_VERBALISATION } from "../components/NavigationAgent";
import { EcranStationnement, formatEuros, formatHeure } from "../components/Stationnement";
import { normaliserPlaque, peutControler } from "../controle";
import { fetchTableauDeBord, MOTIFS, TRANSMISSIONS } from "../infractions";
import { seDeconnecter, useSession } from "../session";
import { theme } from "../theme";
import { EnTeteAgent, STYLES_CONTROLE } from "./ControleVerification";

const RAFRAICHISSEMENT_MS = 30_000;
const NOMS_VEHICULES = { VOITURE: "Voiture", MOTO: "Moto", UTILITAIRE: "Utilitaire" };
const formatJour = new Intl.DateTimeFormat("fr-FR", { weekday: "long", day: "numeric", month: "long" });
const formatPourcent = new Intl.NumberFormat("fr-FR", { style: "percent", maximumFractionDigits: 0 });

/** "25 min", "1 h 05", "2 j" */
function duree(minutes) {
  if (minutes < 60) return `${minutes} min`;
  if (minutes < 24 * 60) return `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
  return `${Math.floor(minutes / (24 * 60))} j`;
}

export default function AccueilAgent() {
  const session = useSession();
  const navigate = useNavigate();
  const agent = session != null && peutControler(session.utilisateur);

  const [tableau, setTableau] = useState(null);
  const [erreur, setErreur] = useState(null);
  const [chargement, setChargement] = useState(false);

  const charger = useCallback(() => {
    setChargement(true);
    return fetchTableauDeBord()
      .then((resultat) => {
        setTableau(resultat);
        setErreur(null);
      })
      .catch(setErreur)
      .finally(() => setChargement(false));
  }, []);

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

  return (
    <EcranStationnement large>
      <style>{STYLES_CONTROLE}</style>
      <style>{STYLES_ACCUEIL}</style>
      <EnTeteAgent utilisateur={session.utilisateur} onDeconnecter={deconnecter} />
      <NavigationAgent actif="accueil" />

      <div className="acc-titre">
        <div>
          <h1 className="ctl-titre">Bonjour {session.utilisateur.prenom}</h1>
          <p className="ctl-texte">
            <span className="acc-jour">{formatJour.format(new Date())}</span>
            {tableau && <> · mis à jour à {formatHeure(tableau.genereLe)}</>}
          </p>
        </div>
        <button type="button" className="acc-actualiser" onClick={charger} disabled={chargement} aria-label="Actualiser le tableau de bord">
          <IconeActualiser tourne={chargement} />
          <span>Actualiser</span>
        </button>
      </div>

      {erreur && (
        <p role="alert" className="ctl-erreur">
          {erreur.message}
          {tableau ? " Les chiffres affichés sont ceux de la dernière mise à jour." : ""}
        </p>
      )}

      <div className="acc-grille">
        <div className="acc-colonne">
          <ControleRapide />
          <MaJournee journee={tableau?.journee} />
        </div>
        <div className="acc-colonne">
          <AControler total={tableau?.totalAControler} vehicules={tableau?.aControler} />
          <Occupation parkings={tableau?.occupation} />
        </div>
      </div>
    </EcranStationnement>
  );
}

/**
 * Contrôler ou verbaliser : une seule saisie de plaque. « Vérifier » (Entrée) ouvre le résultat du contrôle (US10),
 * « Verbaliser » l'écran de verbalisation (US13) avec la plaque, ou sans plaque si le champ est vide.
 */
function ControleRapide() {
  const navigate = useNavigate();
  const [saisie, setSaisie] = useState("");
  const [erreur, setErreur] = useState(null);

  /** La plaque saisie, normalisée ; null avec un message si elle est absente (et obligatoire) ou mal saisie. */
  function lirePlaque(obligatoire) {
    if (saisie.trim() === "") {
      if (obligatoire) setErreur("Saisissez la plaque d'immatriculation du véhicule à contrôler.");
      return null;
    }
    const plaque = normaliserPlaque(saisie);
    if (!plaque) setErreur("Le format de la plaque est invalide : le format attendu est AA-123-AA.");
    return plaque;
  }

  function verifier(evenement) {
    evenement.preventDefault();
    const plaque = lirePlaque(true);
    if (plaque) navigate(`/controle-resultat?plaque=${plaque}`);
  }

  function verbaliser() {
    const plaque = lirePlaque(false);
    if (plaque) navigate(`${ADRESSE_VERBALISATION}?plaque=${plaque}`);
    else if (saisie.trim() === "") navigate(ADRESSE_VERBALISATION);
  }

  return (
    <form className="sta-carte acc-bloc" onSubmit={verifier} noValidate aria-labelledby="acc-titre-controle">
      <h2 id="acc-titre-controle" className="acc-sous-titre">
        Contrôler ou verbaliser
      </h2>
      <div className="acc-controle">
        <input
          className="ctl-plaque acc-plaque"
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
          aria-describedby={erreur ? "acc-plaque-erreur" : undefined}
        />
      </div>
      {erreur && (
        <p id="acc-plaque-erreur" role="alert" className="ctl-erreur">
          {erreur}
        </p>
      )}
      <div className="acc-boutons">
        <button type="submit" className="sta-bouton acc-bouton">
          Vérifier
        </button>
        <button type="button" className="sta-bouton acc-bouton acc-verbaliser" onClick={verbaliser}>
          Verbaliser
        </button>
      </div>
      <p className="acc-note">« Vérifier » contrôle le paiement. « Verbaliser » relève directement une infraction, par exemple un stationnement gênant.</p>
    </form>
  );
}

function MaJournee({ journee }) {
  return (
    <section className="sta-carte acc-bloc" aria-labelledby="acc-titre-journee">
      <h2 id="acc-titre-journee" className="acc-sous-titre">
        Ma journée
      </h2>
      {!journee ? (
        <div className="sta-squelette" style={{ height: 96 }} />
      ) : (
        <>
          <div className="acc-chiffres">
            <Chiffre valeur={journee.infractionsRelevees} libelle={journee.infractionsRelevees > 1 ? "infractions relevées" : "infraction relevée"} />
            <Chiffre valeur={formatEuros(journee.montantTotal)} libelle="d'amendes" />
            <Chiffre
              valeur={journee.aReprendre}
              libelle={journee.aReprendre > 1 ? "envois à reprendre" : "envoi à reprendre"}
              alerte={journee.aReprendre > 0}
            />
          </div>
          <p className="acc-note">
            Équipe : {journee.infractionsEquipe} {journee.infractionsEquipe > 1 ? "infractions" : "infraction"} aujourd'hui.
          </p>
          {journee.infractionsAReprendre.length > 0 && (
            <ul className="acc-liste" aria-label="Envois à reprendre">
              {journee.infractionsAReprendre.map((i) => (
                <li key={i.id}>
                  <Link to={`/verbalisation-resultat?id=${i.id}`} className="acc-reprendre">
                    <span className="acc-immat">{i.immatriculation}</span>
                    <span className="acc-reprendre-texte">
                      <strong>{MOTIFS[i.motif] ?? i.motif}</strong>
                      <span>
                        {TRANSMISSIONS[i.statutTransmission]} · {formatHeure(i.dateInfraction)}
                      </span>
                    </span>
                    <Chevron />
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </section>
  );
}

/** Un chiffre clé de la journée. Une alerte est signalée par une icône et le libellé, pas seulement la couleur. */
function Chiffre({ valeur, libelle, alerte = false }) {
  return (
    <div className={alerte ? "acc-chiffre acc-chiffre--alerte" : "acc-chiffre"}>
      <strong>
        {alerte && <IconeAlerte />}
        {valeur}
      </strong>
      <span>{libelle}</span>
    </div>
  );
}

function AControler({ total, vehicules }) {
  return (
    <section className="sta-carte acc-bloc" aria-labelledby="acc-titre-acontroler">
      <h2 id="acc-titre-acontroler" className="acc-sous-titre">
        À contrôler {vehicules && <span className="acc-compteur">{total}</span>}
      </h2>
      {!vehicules ? (
        <div className="sta-squelette" style={{ height: 120 }} />
      ) : vehicules.length === 0 ? (
        <p className="acc-vide">
          <IconeOk /> Aucun stationnement expiré à contrôler pour le moment.
        </p>
      ) : (
        <>
          <ul className="acc-liste" aria-label="Véhicules au stationnement expiré">
            {vehicules.map((v) => (
              <li key={v.stationnementId} className="acc-vehicule">
                <div className="acc-vehicule-haut">
                  <span className="acc-immat">{v.immatriculation}</span>
                  <span className="acc-depasse">
                    <IconeHorloge /> Expiré depuis {duree(v.minutesDepassement)}
                  </span>
                </div>
                <span className="acc-lieu">
                  {v.parking} · Zone {v.zone} · Place {v.place}
                  {v.typeVehicule ? ` · ${NOMS_VEHICULES[v.typeVehicule] ?? v.typeVehicule}` : ""}
                </span>
                <div className="acc-actions">
                  <Link to={`/controle-resultat?plaque=${v.immatriculation}`} className="sta-bouton sta-bouton--secondaire sta-bouton--compact">
                    Contrôler
                  </Link>
                  <Link
                    to={`${ADRESSE_VERBALISATION}?plaque=${v.immatriculation}&motif=STATIONNEMENT_EXPIRE`}
                    className="sta-bouton sta-bouton--compact acc-verbaliser"
                  >
                    Verbaliser
                  </Link>
                </div>
              </li>
            ))}
          </ul>
          {total > vehicules.length && (
            <p className="acc-note">Et {total - vehicules.length} autres : les plus anciens dépassements sont affichés en premier.</p>
          )}
        </>
      )}
    </section>
  );
}

function Occupation({ parkings }) {
  return (
    <section className="sta-carte acc-bloc" aria-labelledby="acc-titre-occupation">
      <h2 id="acc-titre-occupation" className="acc-sous-titre">
        Occupation en temps réel
      </h2>
      {!parkings ? (
        <div className="sta-squelette" style={{ height: 160 }} />
      ) : (
        <div className="acc-parkings">
          {parkings.map((p) => (
            <div key={p.parkingId} className="acc-parking">
              <div className="acc-parking-haut">
                <strong>{p.parking}</strong>
                {p.aControler > 0 && (
                  <span className="acc-badge">
                    <IconeHorloge /> {p.aControler} à contrôler
                  </span>
                )}
              </div>
              <Jauge occupees={p.occupees + p.reservees} places={p.places - p.horsService} grande />
              <span className="acc-detail">
                <strong>{p.libres}</strong> {p.libres > 1 ? "places libres" : "place libre"} sur {p.places}
                {p.reservees > 0 && ` · ${p.reservees} réservée${p.reservees > 1 ? "s" : ""}`}
                {p.horsService > 0 && ` · ${p.horsService} hors service`}
              </span>
              <ul className="acc-zones" aria-label={`Zones du ${p.parking}`}>
                {p.zones.map((z) => (
                  <li key={z.zoneId} className="acc-zone">
                    <span className="acc-zone-nom">
                      Zone {z.zone} <small>niv. {z.niveau}</small>
                    </span>
                    <Jauge occupees={z.occupees + z.reservees} places={z.places - z.horsService} />
                    <span className="acc-zone-libres">
                      {z.libres} libre{z.libres > 1 ? "s" : ""}
                      {z.aControler > 0 && <span className="acc-zone-alerte"> · {z.aControler} à contrôler</span>}
                    </span>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}

/** Jauge d'occupation : part des places en service occupées ou réservées. Le taux est écrit à côté, en texte. */
function Jauge({ occupees, places, grande = false }) {
  const taux = places > 0 ? occupees / places : 0;
  const texte = `${occupees} occupée${occupees > 1 ? "s" : ""} sur ${places} en service`;
  return (
    <div className={grande ? "acc-jauge acc-jauge--grande" : "acc-jauge"} title={texte}>
      <div
        className="acc-jauge-piste"
        role="meter"
        aria-valuemin={0}
        aria-valuemax={places}
        aria-valuenow={occupees}
        aria-valuetext={`${formatPourcent.format(taux)} occupé, ${texte}`}
      >
        <div className="acc-jauge-remplie" style={{ width: `${Math.round(taux * 100)}%` }} />
      </div>
      <span className="acc-jauge-taux">{formatPourcent.format(taux)}</span>
    </div>
  );
}

function IconeActualiser({ tourne }) {
  return (
    <svg className={tourne ? "acc-tourne" : undefined} width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M21 12a9 9 0 1 1-2.64-6.36" />
      <polyline points="21 3 21 9 15 9" />
    </svg>
  );
}

function IconeHorloge() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="12" cy="12" r="9" />
      <polyline points="12 7 12 12 15 14" />
    </svg>
  );
}

function IconeAlerte() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M12 3 2 20h20L12 3z" />
      <line x1="12" y1="10" x2="12" y2="14" />
      <line x1="12" y1="17" x2="12" y2="17.5" />
    </svg>
  );
}

function IconeOk() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="12" cy="12" r="9" />
      <polyline points="8 12.5 11 15.5 16.5 9.5" />
    </svg>
  );
}

function Chevron() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <polyline points="9 6 15 12 9 18" />
    </svg>
  );
}

const STYLES_ACCUEIL = `
  .acc-titre { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
  .acc-jour::first-letter { text-transform: uppercase; }
  .acc-actualiser {
    flex-shrink: 0; display: inline-flex; align-items: center; gap: 6px; min-height: 44px; padding: 0 12px; cursor: pointer;
    border-radius: 12px; border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink};
    font-family: inherit; font-size: 13.5px; font-weight: 700;
  }
  .acc-actualiser:disabled { cursor: progress; color: ${theme.muted}; }
  .acc-actualiser:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .acc-tourne { animation: acc-tourne 0.9s linear infinite; }
  @keyframes acc-tourne { to { transform: rotate(360deg); } }

  .acc-grille { display: flex; flex-direction: column; gap: 14px; }
  .acc-colonne { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
  .acc-bloc { gap: 12px; min-width: 0; }
  .acc-sous-titre { margin: 0; display: flex; align-items: center; gap: 8px; font-size: 16px; font-weight: 800; }
  .acc-compteur {
    min-width: 24px; height: 24px; padding: 0 7px; box-sizing: border-box; border-radius: 999px;
    display: inline-flex; align-items: center; justify-content: center;
    background: #FEF2F2; color: #991B1B; font-size: 13px; font-weight: 800; font-variant-numeric: tabular-nums;
  }
  .acc-note { margin: 0; font-size: 13px; color: ${theme.muted}; }

  .acc-controle { display: flex; }
  .acc-plaque { flex: 1; min-width: 0; min-height: 64px; padding: 0 6px; font-size: 28px; letter-spacing: 0.04em; }
  .acc-boutons { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
  .acc-bouton { min-height: 52px; font-size: 16px; }

  .acc-chiffres { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; }
  .acc-chiffre { display: flex; flex-direction: column; gap: 4px; padding: 12px 10px; border-radius: 12px; background: ${theme.stat}; border: 1px solid ${theme.border}; min-width: 0; }
  .acc-chiffre strong { display: inline-flex; align-items: center; gap: 4px; font-size: 19px; font-weight: 800; line-height: 1.1; font-variant-numeric: tabular-nums; white-space: nowrap; }
  .acc-chiffre span { font-size: 12.5px; color: ${theme.muted}; line-height: 1.3; }
  .acc-chiffre--alerte { background: ${theme.warningBg}; border-color: ${theme.warningBorder}; }
  .acc-chiffre--alerte strong, .acc-chiffre--alerte span { color: ${theme.warningText}; }

  .acc-liste { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; }
  .acc-immat { flex-shrink: 0; padding: 3px 8px; border-radius: 6px; border: 1.5px solid ${theme.ink}; background: ${theme.surface}; font: 800 14px ui-monospace, SFMono-Regular, Menlo, monospace; letter-spacing: 0.05em; color: ${theme.ink}; }
  .acc-reprendre {
    display: flex; align-items: center; gap: 10px; padding: 10px 12px; min-height: 44px; border-radius: 12px;
    border: 1px solid ${theme.border}; background: ${theme.surface}; color: ${theme.ink}; text-decoration: none;
  }
  .acc-reprendre:hover { border-color: ${theme.borderStrong}; background: ${theme.chip}; }
  .acc-reprendre:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .acc-reprendre-texte { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
  .acc-reprendre-texte strong { font-size: 14px; }
  .acc-reprendre-texte span { font-size: 12.5px; color: ${theme.warningText}; font-weight: 600; }

  .acc-vide { margin: 0; display: flex; align-items: center; gap: 8px; padding: 14px; border-radius: 12px; background: ${theme.successBg}; color: ${theme.successText}; font-size: 14px; font-weight: 600; }
  .acc-vehicule { display: flex; flex-direction: column; gap: 8px; padding: 12px; border-radius: 12px; border: 1px solid ${theme.border}; }
  .acc-vehicule-haut { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
  .acc-depasse { display: inline-flex; align-items: center; gap: 5px; font-size: 13.5px; font-weight: 700; color: #991B1B; }
  .acc-lieu { font-size: 13px; color: ${theme.muted}; }
  .acc-actions { display: flex; gap: 8px; }
  .acc-actions .sta-bouton { flex: 1; min-height: 44px; display: flex; align-items: center; justify-content: center; box-sizing: border-box; }
  .acc-verbaliser { background: #B91C1C; border-color: #B91C1C; }

  .acc-parkings { display: flex; flex-direction: column; gap: 18px; }
  .acc-parking { display: flex; flex-direction: column; gap: 8px; }
  .acc-parking + .acc-parking { padding-top: 18px; border-top: 1px solid ${theme.border}; }
  .acc-parking-haut { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; }
  .acc-parking-haut strong { font-size: 15px; }
  .acc-badge { display: inline-flex; align-items: center; gap: 4px; padding: 3px 9px; border-radius: 999px; background: #FEF2F2; color: #991B1B; font-size: 12px; font-weight: 700; }
  .acc-detail { font-size: 13px; color: ${theme.muted}; }
  .acc-detail strong { color: ${theme.ink}; }

  .acc-jauge { display: flex; align-items: center; gap: 10px; min-width: 0; }
  .acc-jauge-piste { flex: 1; height: 8px; border-radius: 4px; background: ${theme.chip}; overflow: hidden; }
  .acc-jauge--grande .acc-jauge-piste { height: 12px; border-radius: 6px; }
  .acc-jauge-remplie { height: 100%; border-radius: inherit; background: ${theme.accent}; }
  .acc-jauge-taux { width: 40px; flex-shrink: 0; text-align: right; font-size: 13px; font-weight: 700; color: ${theme.ink}; font-variant-numeric: tabular-nums; }
  .acc-jauge--grande .acc-jauge-taux { font-size: 15px; font-weight: 800; }

  .acc-zones { list-style: none; margin: 4px 0 0; padding: 0; display: flex; flex-direction: column; gap: 6px; }
  .acc-zone { display: grid; grid-template-columns: 104px minmax(0, 1fr); grid-template-areas: "nom jauge" ". libres"; column-gap: 10px; align-items: center; }
  .acc-zone-nom { grid-area: nom; font-size: 13px; font-weight: 700; white-space: nowrap; }
  .acc-zone-nom small { font-weight: 500; color: ${theme.muted}; }
  .acc-zone .acc-jauge { grid-area: jauge; }
  .acc-zone-libres { grid-area: libres; font-size: 12px; color: ${theme.muted}; }
  .acc-zone-alerte { color: #991B1B; font-weight: 700; }

  @media (min-width: 900px) {
    .acc-chiffre strong { font-size: 22px; }
    .acc-grille { display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 7fr); align-items: start; gap: 16px; }
    .acc-zone { grid-template-columns: 90px minmax(0, 1fr) 150px; grid-template-areas: "nom jauge libres"; }
    .acc-zone-libres { text-align: right; }
  }
  @media (prefers-reduced-motion: reduce) {
    .acc-tourne { animation: none; }
  }
`;
