/**
 * Écran : Suivi de l'occupation dans le temps (gestionnaire)
 * User Story : US12 – Suivre l'occupation des places dans le temps, afin d'anticiper la demande future
 *
 * Écran du gestionnaire, ouvert par l'onglet « Occupation » : /gestionnaire/occupation.
 * - En haut, les filtres : parking (ou tous les parkings) et période (aujourd'hui, hier, 7 jours, 30 jours, ou des
 *   dates choisies).
 * - Trois chiffres clés sur la période : taux d'occupation moyen, pic d'occupation, nombre de relevés.
 * - Le graphique d'évolution du taux d'occupation (GET /api/gestionnaire/occupation) : survol ou flèches du clavier
 *   pour lire chaque point ; le détail est aussi dans le tableau « Voir les données ».
 *
 * Le taux d'occupation compte les places occupées ou réservées, rapportées aux places en service. Les données
 * viennent des relevés pris tous les quarts d'heure par le serveur ; sur une longue période, chaque point est la
 * moyenne d'un intervalle plus large (1 h, 6 h...). Les filtres sont gardés dans l'adresse (?parkingId=1&periode=30j).
 *
 * Un parking choisi, l'historique d'une de ses places s'affiche en dessous (HistoriquePlace, ?placeId=12).
 */
import React, { useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { Navigate, useNavigate, useSearchParams } from "react-router-dom";
import HistoriquePlace from "../components/HistoriquePlace";
import NavigationAgent, { ADRESSE_ACCUEIL_AGENT, ADRESSE_SUIVI_OCCUPATION } from "../components/NavigationAgent";
import { EcranStationnement } from "../components/Stationnement";
import { fetchParkings } from "../api";
import { peutControler } from "../controle";
import { estGestionnaire, fetchHistoriqueOccupation } from "../occupation";
import { seDeconnecter, useSession } from "../session";
import { theme } from "../theme";
import { EnTeteAgent, STYLES_CONTROLE } from "./ControleVerification";

/** Périodes proposées : du = `debut` jours avant aujourd'hui, au = `fin` jours avant aujourd'hui. */
const PERIODES = [
  { cle: "jour", libelle: "Aujourd'hui", debut: 0, fin: 0 },
  { cle: "hier", libelle: "Hier", debut: 1, fin: 1 },
  { cle: "7j", libelle: "7 derniers jours", debut: 6, fin: 0 },
  { cle: "30j", libelle: "30 derniers jours", debut: 29, fin: 0 },
  { cle: "dates", libelle: "Choisir les dates" },
];
const PERIODE_PAR_DEFAUT = "7j";

const formatTaux = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 1 });
const formatNombre = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 1 });
const formatJour = new Intl.DateTimeFormat("fr-FR", { weekday: "short", day: "2-digit", month: "2-digit" });
const formatJourCourt = new Intl.DateTimeFormat("fr-FR", { day: "2-digit", month: "2-digit" });
const formatHeure = new Intl.DateTimeFormat("fr-FR", { hour: "2-digit", minute: "2-digit" });
const formatPeriode = new Intl.DateTimeFormat("fr-FR", { day: "numeric", month: "long", year: "numeric" });

/** Jour local au format AAAA-MM-JJ (celui qu'attend l'API), `decalage` jours avant aujourd'hui. */
function jourIso(decalage = 0) {
  const date = new Date();
  date.setDate(date.getDate() - decalage);
  const mois = String(date.getMonth() + 1).padStart(2, "0");
  const jour = String(date.getDate()).padStart(2, "0");
  return `${date.getFullYear()}-${mois}-${jour}`;
}

/** "2026-10-19" -> minuit ce jour-là, heure locale. */
function minuit(jour) {
  const [annee, mois, date] = jour.split("-").map(Number);
  return new Date(annee, mois - 1, date);
}

/** "1 h", "6 h", "15 min" */
function libellePas(minutes) {
  if (minutes < 60) return `${minutes} min`;
  if (minutes < 1440) return `${minutes / 60} h`;
  return "1 jour";
}

export default function SuiviOccupation() {
  const session = useSession();
  const navigate = useNavigate();
  const [parametres, setParametres] = useSearchParams();
  const gestionnaire = session != null && estGestionnaire(session.utilisateur);

  // Filtres lus dans l'adresse.
  const parkingId = parametres.get("parkingId") ?? "";
  const placeId = parametres.get("placeId") ?? "";
  const periode = PERIODES.some((p) => p.cle === parametres.get("periode")) ? parametres.get("periode") : PERIODE_PAR_DEFAUT;
  const duChoisi = parametres.get("du") ?? jourIso(6);
  const auChoisi = parametres.get("au") ?? jourIso(0);
  const { du, au } = useMemo(() => {
    const choix = PERIODES.find((p) => p.cle === periode);
    return choix.cle === "dates" ? { du: duChoisi, au: auChoisi } : { du: jourIso(choix.debut), au: jourIso(choix.fin) };
  }, [periode, duChoisi, auChoisi]);

  const [parkings, setParkings] = useState([]);
  const [donnees, setDonnees] = useState(null);
  const [chargement, setChargement] = useState(true);
  const [erreur, setErreur] = useState(null);

  useEffect(() => {
    if (!gestionnaire) return;
    fetchParkings()
      .then((liste) => setParkings([...liste].sort((a, b) => a.nom.localeCompare(b.nom, "fr"))))
      .catch(() => setParkings([]));
  }, [gestionnaire]);

  // Les données précédentes restent affichées (estompées) pendant le chargement : pas de saut de mise en page.
  useEffect(() => {
    if (!gestionnaire) return undefined;
    let annule = false;
    setChargement(true);
    setErreur(null);
    fetchHistoriqueOccupation({ parkingId, du, au })
      .then((resultat) => !annule && setDonnees(resultat))
      .catch((echec) => !annule && setErreur(echec))
      .finally(() => !annule && setChargement(false));
    return () => {
      annule = true;
    };
  }, [gestionnaire, parkingId, du, au]);

  if (!session) return <Navigate to="/connexion" replace state={{ retour: ADRESSE_SUIVI_OCCUPATION }} />;
  if (!gestionnaire) return <Navigate to={peutControler(session.utilisateur) ? ADRESSE_ACCUEIL_AGENT : "/"} replace />;
  if (erreur?.code === "NON_AUTHENTIFIE") {
    return <Navigate to="/connexion" replace state={{ retour: ADRESSE_SUIVI_OCCUPATION }} />;
  }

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

  function choisirPeriode(cle) {
    // « Choisir les dates » part de la période affichée jusque-là.
    filtrer(cle === "dates" ? { periode: cle, du, au } : { periode: cle, du: "", au: "" });
  }

  const nomParking = parkingId ? (donnees?.parking ?? parkings.find((p) => String(p.id) === parkingId)?.nom) : "Tous les parkings";

  return (
    <EcranStationnement large>
      <style>{STYLES_CONTROLE}</style>
      <style>{STYLES_SUIVI}</style>
      <EnTeteAgent utilisateur={session.utilisateur} onDeconnecter={deconnecter} />
      <NavigationAgent actif="occupation" />

      <div className="suo-titre">
        <h1 className="ctl-titre">Suivi de l'occupation</h1>
        <p className="ctl-texte">
          Évolution du taux d'occupation des places, pour anticiper la demande.
        </p>
      </div>

      <section className="sta-carte suo-filtres" aria-label="Filtres">
        <label className="suo-champ">
          <span>Parking</span>
          <select value={parkingId} onChange={(e) => filtrer({ parkingId: e.target.value, placeId: "" })}>
            <option value="">Tous les parkings</option>
            {parkings.map((p) => (
              <option key={p.id} value={p.id}>
                {p.nom}
              </option>
            ))}
          </select>
        </label>
        <label className="suo-champ">
          <span>Période</span>
          <select value={periode} onChange={(e) => choisirPeriode(e.target.value)}>
            {PERIODES.map((p) => (
              <option key={p.cle} value={p.cle}>
                {p.libelle}
              </option>
            ))}
          </select>
        </label>
        {periode === "dates" && (
          <>
            <label className="suo-champ">
              <span>Du</span>
              <input type="date" value={duChoisi} max={auChoisi} onChange={(e) => e.target.value && filtrer({ du: e.target.value })} />
            </label>
            <label className="suo-champ">
              <span>Au</span>
              <input type="date" value={auChoisi} min={duChoisi} onChange={(e) => e.target.value && filtrer({ au: e.target.value })} />
            </label>
          </>
        )}
      </section>

      {erreur && (
        <p role="alert" className="ctl-erreur">
          {erreur.message}
        </p>
      )}

      {!donnees && !erreur && (
        <div role="status" aria-label="Chargement du suivi" className="suo-chargement">
          <div className="suo-chiffres">
            {[0, 1, 2].map((i) => (
              <div key={i} className="sta-squelette" style={{ height: 92, borderRadius: 14 }} />
            ))}
          </div>
          <div className="sta-squelette" style={{ height: 320, borderRadius: 14 }} />
        </div>
      )}

      {donnees && (
        <div className={chargement ? "suo-contenu suo-contenu--charge" : "suo-contenu"} aria-busy={chargement}>
          <h2 className="suo-sous-titre">
            {nomParking}
            <span>
              {" "}
              · {du === au ? `le ${formatPeriode.format(minuit(du))}` : `du ${formatPeriode.format(minuit(du))} au ${formatPeriode.format(minuit(au))}`}
            </span>
          </h2>

          <div className="suo-chiffres">
            <div className="sta-carte suo-chiffre">
              <span>Taux d'occupation moyen</span>
              <strong>{donnees.tauxMoyen == null ? "–" : `${formatTaux.format(donnees.tauxMoyen)} %`}</strong>
              <small>places occupées ou réservées</small>
            </div>
            <div className="sta-carte suo-chiffre">
              <span>Pic d'occupation</span>
              <strong>{donnees.pic ? `${formatTaux.format(donnees.pic.taux)} %` : "–"}</strong>
              <small>
                {donnees.pic
                  ? `${formatJour.format(new Date(donnees.pic.date))} à ${formatHeure.format(new Date(donnees.pic.date))}`
                  : "aucun relevé"}
              </small>
            </div>
            <div className="sta-carte suo-chiffre">
              <span>Relevés</span>
              <strong>{donnees.nombreReleves.toLocaleString("fr-FR")}</strong>
              <small>
                {donnees.pasMinutes > 15
                  ? `moyennés par intervalles de ${libellePas(donnees.pasMinutes)}`
                  : "un relevé par quart d'heure"}
              </small>
            </div>
          </div>

          <section className="sta-carte suo-graphique" aria-labelledby="suo-graphique-titre">
            <h3 id="suo-graphique-titre" className="suo-graphique-titre">
              Taux d'occupation <span>en % des places en service</span>
            </h3>
            {donnees.points.length === 0 ? (
              <div className="suo-vide" role="status">
                <strong>Aucun relevé sur cette période</strong>
                <span>L'occupation est relevée tous les quarts d'heure : choisissez une période plus récente.</span>
              </div>
            ) : (
              <GraphiqueOccupation donnees={donnees} />
            )}
          </section>

          {donnees.points.length > 0 && <TableauDonnees donnees={donnees} />}
        </div>
      )}

      {parkingId ? (
        <HistoriquePlace parkingId={parkingId} placeId={placeId} du={du} au={au} onChoisirPlace={(id) => filtrer({ placeId: id })} />
      ) : (
        <p className="sta-carte suo-astuce">Choisissez un parking pour voir aussi l'historique de chacune de ses places.</p>
      )}
    </EcranStationnement>
  );
}

const HAUTEUR_TRACE = 220;
const MARGES = { haut: 22, droite: 52, bas: 30, gauche: 44 };
const GRADUATIONS_TAUX = [0, 25, 50, 75, 100];
const MINUTE = 60 * 1000;

/**
 * Courbe du taux d'occupation, sur toute la période demandée (de minuit le premier jour à minuit après le dernier).
 * Une courbe, une couleur : le titre suffit, pas de légende. La courbe s'interrompt là où des relevés manquent.
 * Survol, toucher ou flèches gauche / droite : un repère vertical et une bulle donnent le détail du point.
 */
function GraphiqueOccupation({ donnees }) {
  const conteneur = useRef(null);
  const [largeur, setLargeur] = useState(640);
  const [actif, setActif] = useState(null);

  useLayoutEffect(() => {
    const element = conteneur.current;
    if (!element) return undefined;
    const observer = new ResizeObserver(([entree]) => setLargeur(Math.max(280, entree.contentRect.width)));
    observer.observe(element);
    return () => observer.disconnect();
  }, []);

  // Nouvelle période ou nouveau parking : la bulle se referme.
  useEffect(() => setActif(null), [donnees]);

  const debut = minuit(donnees.du).getTime();
  const fin = minuit(donnees.au).getTime() + 24 * 60 * MINUTE;
  const pas = donnees.pasMinutes * MINUTE;
  const largeurTrace = largeur - MARGES.gauche - MARGES.droite;
  const x = (instant) => MARGES.gauche + ((instant - debut) / (fin - debut)) * largeurTrace;
  const y = (taux) => MARGES.haut + (1 - taux / 100) * HAUTEUR_TRACE;

  // Chaque point est placé au milieu de son intervalle (à l'heure du relevé quand il n'y a pas de regroupement).
  const points = useMemo(
    () =>
      donnees.points.map((p) => {
        const instant = new Date(p.debut).getTime() + (donnees.pasMinutes > 15 ? pas / 2 : 0);
        return { ...p, instant, px: x(instant), py: y(p.taux) };
      }),
    [donnees, largeur],
  );

  // Tronçons continus : un écart de plus de deux intervalles entre deux points est un trou dans les relevés.
  const troncons = useMemo(() => {
    const liste = [];
    points.forEach((p, i) => {
      if (i === 0 || p.instant - points[i - 1].instant > 2 * pas) liste.push([]);
      liste[liste.length - 1].push(p);
    });
    return liste;
  }, [points, pas]);

  const graduationsTemps = useMemo(() => graduations(debut, fin, largeurTrace), [debut, fin, largeurTrace]);
  // Le pic est le plus haut relevé (tauxMax de l'intervalle quand les points sont des moyennes) : c'est le même
  // chiffre que « Pic d'occupation » au-dessus du graphique.
  const valeurPic = (p) => p.tauxMax ?? p.taux;
  const indicePic = points.reduce((meilleur, p, i) => (valeurPic(p) > valeurPic(points[meilleur]) ? i : meilleur), 0);
  const dernier = points.length - 1;
  const hauteur = MARGES.haut + HAUTEUR_TRACE + MARGES.bas;

  function survoler(evenement) {
    const rect = evenement.currentTarget.getBoundingClientRect();
    const position = ((evenement.clientX - rect.left) / rect.width) * largeur;
    let proche = 0;
    points.forEach((p, i) => {
      if (Math.abs(p.px - position) < Math.abs(points[proche].px - position)) proche = i;
    });
    setActif(proche);
  }

  function clavier(evenement) {
    const touches = { ArrowLeft: -1, ArrowRight: 1 };
    if (evenement.key in touches) {
      evenement.preventDefault();
      setActif((i) => Math.min(dernier, Math.max(0, (i ?? (touches[evenement.key] > 0 ? -1 : dernier + 1)) + touches[evenement.key])));
    } else if (evenement.key === "Home" || evenement.key === "End") {
      evenement.preventDefault();
      setActif(evenement.key === "Home" ? 0 : dernier);
    } else if (evenement.key === "Escape") {
      setActif(null);
    }
  }

  const point = actif == null ? null : points[actif];

  return (
    <div className="suo-trace" ref={conteneur}>
      <svg
        width={largeur}
        height={hauteur}
        viewBox={`0 0 ${largeur} ${hauteur}`}
        role="img"
        tabIndex={0}
        aria-label={`Évolution du taux d'occupation : moyenne ${formatTaux.format(donnees.tauxMoyen)} %, pic ${formatTaux.format(donnees.pic.taux)} %. Flèches gauche et droite pour parcourir les points.`}
        onPointerMove={survoler}
        onPointerDown={survoler}
        onPointerLeave={(e) => e.pointerType === "mouse" && setActif(null)}
        onKeyDown={clavier}
        onBlur={() => setActif(null)}
      >
        {/* Grille et axe des taux */}
        {GRADUATIONS_TAUX.map((taux) => (
          <g key={taux}>
            <line x1={MARGES.gauche} x2={MARGES.gauche + largeurTrace} y1={y(taux)} y2={y(taux)} stroke={taux === 0 ? theme.borderStrong : theme.border} strokeWidth="1" />
            <text x={MARGES.gauche - 8} y={y(taux)} dy="0.32em" textAnchor="end" className="suo-axe">
              {taux} %
            </text>
          </g>
        ))}
        {/* Axe du temps */}
        {graduationsTemps.map(({ instant, libelle }) => (
          <text key={instant} x={x(instant)} y={MARGES.haut + HAUTEUR_TRACE + 20} textAnchor="middle" className="suo-axe">
            {libelle}
          </text>
        ))}

        {/* Aire et courbe */}
        {troncons.map((troncon) => {
          const ligne = troncon.map((p, i) => `${i === 0 ? "M" : "L"}${p.px.toFixed(1)},${p.py.toFixed(1)}`).join("");
          const aire = `${ligne}L${troncon[troncon.length - 1].px.toFixed(1)},${y(0)}L${troncon[0].px.toFixed(1)},${y(0)}Z`;
          return (
            <g key={troncon[0].instant}>
              <path d={aire} fill={theme.accent} fillOpacity="0.1" />
              {troncon.length > 1 ? (
                <path d={ligne} fill="none" stroke={theme.accent} strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
              ) : (
                <circle cx={troncon[0].px} cy={troncon[0].py} r="2.5" fill={theme.accent} />
              )}
            </g>
          );
        })}

        {/* Repères : l'intervalle du pic (avec la valeur du pic relevé, comme le chiffre clé) et la dernière valeur. */}
        <Repere point={points[indicePic]} libelle={`pic ${formatTaux.format(valeurPic(points[indicePic]))} %`} largeur={largeur} y={y} />
        {dernier !== indicePic && (
          <g>
            <circle cx={points[dernier].px} cy={points[dernier].py} r="4" fill={theme.accent} stroke={theme.surface} strokeWidth="2" />
            <text x={points[dernier].px + 8} y={points[dernier].py} dy="0.32em" className="suo-valeur">
              {formatTaux.format(points[dernier].taux)} %
            </text>
          </g>
        )}

        {/* Repère vertical du point survolé */}
        {point && (
          <g pointerEvents="none">
            <line x1={point.px} x2={point.px} y1={MARGES.haut} y2={y(0)} stroke={theme.ink} strokeOpacity="0.35" strokeWidth="1" />
            <circle cx={point.px} cy={point.py} r="5" fill={theme.accent} stroke={theme.surface} strokeWidth="2" />
          </g>
        )}
      </svg>

      {point && <Bulle point={point} pasMinutes={donnees.pasMinutes} largeur={largeur} />}
    </div>
  );
}

/** Le point le plus haut de la courbe, marqué et légendé au-dessus. */
function Repere({ point, libelle, largeur, y }) {
  const versLaGauche = point.px > largeur - 90;
  return (
    <g>
      <circle cx={point.px} cy={point.py} r="4" fill={theme.accent} stroke={theme.surface} strokeWidth="2" />
      <text
        x={point.px + (versLaGauche ? -8 : 8)}
        y={Math.max(y(100) - 8, point.py - 10)}
        textAnchor={versLaGauche ? "end" : "start"}
        className="suo-valeur"
      >
        {libelle}
      </text>
    </g>
  );
}

function Bulle({ point, pasMinutes, largeur }) {
  const debut = new Date(point.debut);
  const quand =
    pasMinutes >= 1440
      ? formatJour.format(debut)
      : pasMinutes > 15
        ? `${formatJour.format(debut)}, ${formatHeure.format(debut)} – ${formatHeure.format(new Date(debut.getTime() + pasMinutes * MINUTE))}`
        : `${formatJour.format(debut)} à ${formatHeure.format(debut)}`;
  const aGauche = point.px > largeur / 2;
  const enService = point.places - point.horsService;
  return (
    <div
      className="suo-bulle"
      role="status"
      style={aGauche ? { right: largeur - point.px + 12 } : { left: point.px + 12 }}
    >
      <span className="suo-bulle-quand">{quand}</span>
      <strong>{formatTaux.format(point.taux)} %</strong>
      <span>
        {formatNombre.format(point.occupees + point.reservees)} places prises{pasMinutes > 15 ? " en moyenne" : ""} sur{" "}
        {formatNombre.format(enService)}
      </span>
      {point.reservees > 0 && <span>dont {formatNombre.format(point.reservees)} réservées</span>}
      {pasMinutes > 15 && <span>Plus haut sur l'intervalle : {formatTaux.format(point.tauxMax)} %</span>}
    </div>
  );
}

/** Le détail de chaque point, pour lire les valeurs sans le graphique. */
function TableauDonnees({ donnees }) {
  const regroupe = donnees.pasMinutes > 15;
  return (
    <details className="sta-carte suo-donnees">
      <summary>Voir les données ({donnees.points.length} {regroupe ? "intervalles" : "relevés"})</summary>
      <div className="suo-tableau">
        <table>
          <thead>
            <tr>
              <th scope="col">{regroupe ? `Intervalle de ${libellePas(donnees.pasMinutes)}` : "Relevé"}</th>
              <th scope="col">Taux</th>
              {regroupe && <th scope="col">Taux le plus haut</th>}
              <th scope="col">Occupées</th>
              <th scope="col">Réservées</th>
              <th scope="col">Libres</th>
              <th scope="col">Hors service</th>
            </tr>
          </thead>
          <tbody>
            {donnees.points.map((p) => {
              const debut = new Date(p.debut);
              return (
                <tr key={p.debut}>
                  <th scope="row">
                    {donnees.pasMinutes >= 1440 ? formatJour.format(debut) : `${formatJour.format(debut)} ${formatHeure.format(debut)}`}
                  </th>
                  <td>{formatTaux.format(p.taux)} %</td>
                  {regroupe && <td>{formatTaux.format(p.tauxMax)} %</td>}
                  <td>{formatNombre.format(p.occupees)}</td>
                  <td>{formatNombre.format(p.reservees)}</td>
                  <td>{formatNombre.format(p.libres)}</td>
                  <td>{formatNombre.format(p.horsService)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </details>
  );
}

/**
 * Graduations de l'axe du temps, environ une tous les 80 px : des heures sur un ou deux jours, des jours au-delà.
 */
function graduations(debut, fin, largeurTrace) {
  const nombreMax = Math.max(2, Math.floor(largeurTrace / 80));
  const heures = (fin - debut) / (60 * MINUTE);
  const liste = [];
  if (heures <= 48) {
    const pasHeures = [1, 2, 3, 4, 6, 12, 24].find((h) => heures / h <= nombreMax) ?? 24;
    for (let instant = debut; instant <= fin; instant += pasHeures * 60 * MINUTE) {
      const date = new Date(instant);
      liste.push({
        instant,
        libelle: date.getHours() === 0 && heures > 24 ? formatJourCourt.format(date) : `${String(date.getHours()).padStart(2, "0")} h`,
      });
    }
    return liste;
  }
  const jours = Math.round(heures / 24);
  const pasJours = [1, 2, 3, 5, 7, 14, 30, 61].find((j) => jours / j <= nombreMax) ?? 61;
  for (let j = 0; j <= jours; j += pasJours) {
    const date = minuitPlus(debut, j);
    liste.push({ instant: date.getTime(), libelle: jours <= 7 ? formatJour.format(date) : formatJourCourt.format(date) });
  }
  return liste;
}

/** Minuit, `jours` jours après `debut` (en jours du calendrier : juste au passage à l'heure d'été ou d'hiver). */
function minuitPlus(debut, jours) {
  const date = new Date(debut);
  date.setDate(date.getDate() + jours);
  return date;
}

const STYLES_SUIVI = `
  .suo-titre { display: flex; flex-direction: column; gap: 4px; }
  .suo-sous-titre { margin: 4px 0 0; font-size: 16px; font-weight: 800; }
  .suo-sous-titre span { color: ${theme.muted}; font-weight: 600; }

  .suo-filtres { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; padding: 14px; }
  .suo-champ { display: flex; flex-direction: column; gap: 6px; min-width: 0; margin: 0; }
  .suo-champ > span { font-size: 12.5px; font-weight: 700; color: ${theme.muted}; }
  .suo-champ select, .suo-champ input {
    width: 100%; min-width: 0; box-sizing: border-box; min-height: 44px; padding: 0 10px; border-radius: 10px;
    border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink}; font-family: inherit; font-size: 14px; font-weight: 600;
  }
  .suo-champ select:focus-visible, .suo-champ input:focus-visible { outline: 3px solid ${theme.accent}; outline-offset: 1px; }

  .suo-chargement, .suo-contenu { display: flex; flex-direction: column; gap: 12px; }
  .suo-contenu { transition: opacity 0.15s ease; }
  .suo-contenu--charge { opacity: 0.55; }

  .suo-chiffres { display: grid; grid-template-columns: 1fr; gap: 10px; }
  .suo-chiffre { gap: 2px; padding: 14px 16px; }
  .suo-chiffre span { font-size: 13px; font-weight: 700; color: ${theme.muted}; }
  .suo-chiffre strong { font-size: 28px; font-weight: 800; line-height: 1.15; color: ${theme.ink}; }
  .suo-chiffre small { font-size: 12.5px; color: ${theme.muted}; }

  .suo-graphique { gap: 8px; padding: 16px 12px 10px; }
  .suo-graphique-titre { margin: 0 4px; font-size: 15px; font-weight: 800; }
  .suo-graphique-titre span { font-size: 13px; font-weight: 600; color: ${theme.muted}; }
  .suo-trace { position: relative; width: 100%; }
  .suo-trace svg { display: block; touch-action: pan-y; cursor: crosshair; }
  .suo-trace svg:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; border-radius: 6px; }
  .suo-axe { font-size: 11.5px; fill: ${theme.muted}; font-variant-numeric: tabular-nums; }
  .suo-valeur { font-size: 12.5px; font-weight: 700; fill: ${theme.ink}; }
  .suo-bulle {
    position: absolute; top: 8px; z-index: 1; display: flex; flex-direction: column; gap: 2px; min-width: 150px; max-width: 220px;
    padding: 10px 12px; border-radius: 10px; background: ${theme.surface}; border: 1px solid ${theme.border};
    box-shadow: 0 6px 20px rgba(18, 21, 28, 0.12); font-size: 12.5px; color: ${theme.muted}; pointer-events: none;
  }
  .suo-bulle strong { font-size: 18px; font-weight: 800; color: ${theme.ink}; }
  .suo-bulle-quand { font-weight: 700; color: ${theme.ink}; }
  .suo-vide { display: flex; flex-direction: column; align-items: center; gap: 6px; padding: 48px 12px; text-align: center; }
  .suo-vide span { font-size: 14px; color: ${theme.muted}; }

  .suo-astuce { padding: 14px 16px; margin: 0; font-size: 14px; color: ${theme.muted}; }

  .suo-donnees { padding: 0; }
  .suo-donnees summary { padding: 14px 16px; font-size: 14px; font-weight: 700; cursor: pointer; }
  .suo-donnees summary:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: -3px; border-radius: 14px; }
  .suo-tableau { max-height: 360px; overflow: auto; border-top: 1px solid ${theme.border}; }
  .suo-tableau table { width: 100%; border-collapse: collapse; font-size: 13px; font-variant-numeric: tabular-nums; }
  .suo-tableau th, .suo-tableau td { padding: 8px 12px; text-align: right; white-space: nowrap; border-bottom: 1px solid ${theme.border}; }
  .suo-tableau th:first-child { text-align: left; font-weight: 600; }
  .suo-tableau thead th { position: sticky; top: 0; background: ${theme.stat}; color: ${theme.muted}; font-size: 12px; font-weight: 700; }

  @media (min-width: 900px) {
    .suo-filtres { grid-template-columns: repeat(4, minmax(0, 1fr)); }
    .suo-chiffres { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  }
`;
