/**
 * Écran : Tableau de bord analytique (gestionnaire)
 * User Story : US13 du Jira – Consulter un tableau de bord analytique, pour mieux comprendre la demande de stationnement
 * Responsable : Daniel Murugarajah
 *
 * À ne pas confondre avec l'« US13 » du code et de la doc, qui est la verbalisation (Verbalisation.jsx) : ici, c'est
 * l'US13 du Jira. Écran du gestionnaire : /statistiques. Une seule requête : GET /api/statistiques/tableau-de-bord.
 *
 * - Filtres en haut : période (7, 30 ou 90 derniers jours, ou dates choisies) et parking. Ils sont gardés dans
 *   l'adresse (?du=2026-10-01&au=2026-10-23&parkingId=1) : un lien partagé rouvre la même analyse.
 * - Indicateurs clés : taux d'occupation moyen et pic d'affluence (calculés sur les relevés de l'historisation, comme
 *   l'écran « Occupation », US12), heure de pointe de la journée, taux d'infractions (pour 100 stationnements).
 * - Graphiques : occupation par jour, profil horaire (heure de pointe en couleur pleine), infractions par jour,
 *   occupation par jour de la semaine, occupation et infractions par zone, infractions par motif. Chaque graphique se
 *   lit au survol ou au clavier, et a son tableau « Voir les données ».
 *
 * Écran réservé aux gestionnaires : sans session il renvoie à la connexion, et un autre compte y lit que l'écran ne
 * lui est pas destiné. Les onglets en haut sont ceux de l'agent (NavigationAgent), plus ceux du gestionnaire.
 */
import React, { useEffect, useState } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import { Barres, COULEURS, Colonnes, Courbe, DonneesDuGraphique, STYLES_GRAPHIQUES, pourcent } from "../components/Graphiques";
import NavigationAgent, { ADRESSE_ACCUEIL_AGENT, ADRESSE_STATISTIQUES } from "../components/NavigationAgent";
import { EcranStationnement } from "../components/Stationnement";
import { MOTIFS } from "../infractions";
import { seDeconnecter, useSession } from "../session";
import { ErreurStatistiques, fetchParkingsStatistiques, fetchTableauDeBordAnalytique, peutConsulterStatistiques } from "../statistiques";
import { theme } from "../theme";
import { STYLES_CONTROLE } from "./ControleVerification";

/** Périodes proposées en un clic : les N derniers jours, aujourd'hui compris. */
const PERIODES = [7, 30, 90];

const formatJourCourt = new Intl.DateTimeFormat("fr-FR", { day: "numeric", month: "short" });
const formatJourLong = new Intl.DateTimeFormat("fr-FR", { weekday: "long", day: "numeric", month: "long", year: "numeric" });
const formatJourPic = new Intl.DateTimeFormat("fr-FR", { weekday: "short", day: "numeric", month: "short" });
const formatHeure = new Intl.DateTimeFormat("fr-FR", { hour: "2-digit", minute: "2-digit" });
const formatNombre = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 1 });

/** "2026-10-23" pour la date locale donnée. */
function jourIso(date) {
  const deux = (n) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${deux(date.getMonth() + 1)}-${deux(date.getDate())}`;
}

/** Date locale d'un jour "AAAA-MM-JJ" (sans décalage de fuseau). */
function dateDuJour(iso) {
  const [a, m, j] = iso.split("-").map(Number);
  return new Date(a, m - 1, j);
}

function ilYA(jours) {
  const date = new Date();
  date.setDate(date.getDate() - jours);
  return jourIso(date);
}

/** "3 h 51", "45 min" */
function duree(minutes) {
  if (minutes == null) return "—";
  if (minutes < 60) return `${minutes} min`;
  return `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
}

/** "10 h 15", "9 h" : l'heure d'un relevé d'occupation. */
function heureDuReleve(iso) {
  const date = new Date(iso);
  return date.getMinutes() ? `${date.getHours()} h ${String(date.getMinutes()).padStart(2, "0")}` : `${date.getHours()} h`;
}

/** "11 h – 12 h" */
function tranche(heure) {
  return `${heure} h – ${(heure + 1) % 24} h`;
}

export default function TableauDeBordAnalytique() {
  const session = useSession();
  const navigate = useNavigate();
  const [parametres, setParametres] = useSearchParams();
  const gestionnaire = session != null && peutConsulterStatistiques(session.utilisateur);

  const du = parametres.get("du") ?? "";
  const au = parametres.get("au") ?? "";
  const parkingId = parametres.get("parkingId") ?? "";

  const [parkings, setParkings] = useState(null);
  const [tableau, setTableau] = useState(null);
  const [chargement, setChargement] = useState(true);
  const [erreur, setErreur] = useState(null);
  const [essai, setEssai] = useState(0);
  // Dates saisies dans le formulaire « Période personnalisée », appliquées par « Afficher ».
  const [saisieDu, setSaisieDu] = useState(du);
  const [saisieAu, setSaisieAu] = useState(au);

  useEffect(() => {
    if (!gestionnaire) return undefined;
    let annule = false;
    fetchParkingsStatistiques()
      .then((resultat) => !annule && setParkings(resultat))
      .catch(() => !annule && setParkings([]));
    return () => {
      annule = true;
    };
  }, [gestionnaire]);

  useEffect(() => {
    if (!gestionnaire) return undefined;
    let annule = false;
    setChargement(true);
    setErreur(null);
    fetchTableauDeBordAnalytique({ du, au, parkingId })
      .then((resultat) => {
        if (annule) return;
        setTableau(resultat);
        setSaisieDu(resultat.periode.du);
        setSaisieAu(resultat.periode.au);
      })
      .catch((echec) => !annule && setErreur(echec))
      .finally(() => !annule && setChargement(false));
    return () => {
      annule = true;
    };
  }, [gestionnaire, du, au, parkingId, essai]);

  if (!session || erreur?.code === "NON_AUTHENTIFIE") {
    return <Navigate to="/connexion" replace state={{ retour: ADRESSE_STATISTIQUES }} />;
  }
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
            Le tableau de bord analytique est réservé aux gestionnaires du parking. Votre compte n'a pas ce rôle.
          </p>
          <Link to={agent ? ADRESSE_ACCUEIL_AGENT : "/"} className="sta-bouton sta-bouton--secondaire">
            {agent ? "Retour à l'accueil de l'agent" : "Retour à la carte"}
          </Link>
        </section>
      </EcranStationnement>
    );
  }

  /** Remplace les filtres de l'adresse (une valeur vide retire le filtre). */
  function filtrer(valeurs) {
    const suivants = new URLSearchParams(parametres);
    Object.entries(valeurs).forEach(([cle, valeur]) => {
      if (valeur === "" || valeur == null) suivants.delete(cle);
      else suivants.set(cle, valeur);
    });
    setParametres(suivants, { replace: true });
  }

  function appliquerDates(evenement) {
    evenement.preventDefault();
    filtrer({ du: saisieDu, au: saisieAu });
  }

  const aujourdHui = jourIso(new Date());
  const periodeActive = tableau
    ? PERIODES.find((n) => tableau.periode.au === aujourdHui && tableau.periode.du === ilYA(n - 1))
    : PERIODES.find((n) => (du === "" && au === "" ? n === 7 : du === ilYA(n - 1) && au === aujourdHui));
  const erreurPeriode = erreur instanceof ErreurStatistiques && (erreur.code === "PERIODE_INVALIDE" || erreur.code === "PARKING_INCONNU");

  return (
    <EcranStationnement large>
      <style>{STYLES_CONTROLE}</style>
      <style>{STYLES_GRAPHIQUES}</style>
      <style>{STYLES_ANALYTIQUE}</style>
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
      <NavigationAgent actif="statistiques" />

      <div className="ana-titre">
        <h1 className="ctl-titre">Tableau de bord analytique</h1>
        <p className="ctl-texte">Comprendre la demande de stationnement : occupation, pics d'affluence et infractions.</p>
      </div>

      <section className="sta-carte ana-filtres" aria-label="Filtres">
        <div className="ana-periodes" role="group" aria-label="Période">
          {PERIODES.map((n) => (
            <button
              key={n}
              type="button"
              aria-pressed={periodeActive === n}
              onClick={() => filtrer({ du: ilYA(n - 1), au: aujourdHui })}
            >
              {n} jours
            </button>
          ))}
        </div>
        <form className="ana-dates" onSubmit={appliquerDates}>
          <label className="ana-champ">
            <span>Du</span>
            <input type="date" value={saisieDu} max={aujourdHui} onChange={(e) => setSaisieDu(e.target.value)} required />
          </label>
          <label className="ana-champ">
            <span>Au</span>
            <input type="date" value={saisieAu} min={saisieDu || undefined} onChange={(e) => setSaisieAu(e.target.value)} required />
          </label>
          <button type="submit" className="sta-bouton sta-bouton--secondaire sta-bouton--compact">
            Afficher
          </button>
        </form>
        <label className="ana-champ ana-parking">
          <span>Parking</span>
          <select value={parkingId} onChange={(e) => filtrer({ parkingId: e.target.value })} disabled={!parkings}>
            <option value="">Tous les parkings</option>
            {parkings?.map((p) => (
              <option key={p.id} value={p.id}>
                {p.nom}
              </option>
            ))}
          </select>
        </label>
      </section>

      {erreur && (
        <div role="alert" className="ctl-erreur ana-erreur">
          <span>{erreur.message}</span>
          {!erreurPeriode && (
            <button type="button" className="sta-bouton sta-bouton--secondaire sta-bouton--compact" onClick={() => setEssai((n) => n + 1)}>
              Réessayer
            </button>
          )}
        </div>
      )}

      {tableau && <Analyse tableau={tableau} chargement={chargement} />}
      {!tableau && chargement && !erreur && <p className="ctl-texte ana-attente">Calcul des indicateurs…</p>}
    </EcranStationnement>
  );
}

function Analyse({ tableau, chargement }) {
  const { periode, indicateurs, parking } = tableau;
  const fin = new Date(periode.fin);
  const finAujourdHui = periode.au >= jourIso(fin) && jourIso(fin) === jourIso(new Date());
  const vide = indicateurs.stationnements === 0 && indicateurs.infractions === 0 && !indicateurs.tauxOccupationMoyen;

  // Le dernier jour est partiel quand l'analyse s'arrête maintenant : il est signalé sur la courbe.
  const jourPartiel = finAujourdHui ? jourIso(fin) : null;
  const jours = tableau.parJour.map((j) => ({
    cle: j.date,
    etiquette: formatJourCourt.format(dateDuJour(j.date)),
    titre:
      j.date === jourPartiel
        ? `Aujourd'hui, jusqu'à ${formatHeure.format(fin)} (journée en cours)`
        : formatJourLong.format(dateDuJour(j.date)),
    valeur: j.tauxOccupation,
  }));
  const infractionsParJour = tableau.parJour.map((j) => ({
    cle: j.date,
    etiquette: formatJourCourt.format(dateDuJour(j.date)),
    titre: `${formatJourLong.format(dateDuJour(j.date))} · ${j.infractions > 1 ? "infractions" : "infraction"}`,
    valeur: j.infractions,
  }));
  const heures = tableau.profilHoraire.map((h) => ({
    cle: h.heure,
    etiquette: `${h.heure} h`,
    titre: `${tranche(h.heure)}, en moyenne`,
    valeur: h.tauxOccupation,
  }));
  const semaine = tableau.profilHebdomadaire.map((j) => ({
    cle: j.jour,
    etiquette: j.libelle.slice(0, 3),
    titre: `Le ${j.libelle}, en moyenne`,
    valeur: j.tauxOccupation,
  }));
  const jourCharge = tableau.profilHebdomadaire.reduce(
    (meilleur, j) => (j.tauxOccupation != null && (meilleur == null || j.tauxOccupation > meilleur.tauxOccupation) ? j : meilleur),
    null,
  );
  const plusDInfractions = tableau.parJour.reduce((m, j) => (m == null || j.infractions > m.infractions ? j : m), null);

  return (
    <div className="ana-contenu" aria-busy={chargement}>
      <p className="ana-periode">
        <strong>
          {periode.du === periode.au
            ? formatJourLong.format(dateDuJour(periode.du))
            : `Du ${formatJourLong.format(dateDuJour(periode.du))} au ${formatJourLong.format(dateDuJour(periode.au))}`}
        </strong>
        <span>
          {parking ? parking.nom : "Tous les parkings"} · {indicateurs.places} places en service
          {finAujourdHui && <> · données jusqu'à {formatHeure.format(fin)}</>}
          {chargement && <> · mise à jour…</>}
        </span>
      </p>

      {vide && (
        <div className="sta-carte ana-vide" role="status">
          <strong>Aucune donnée sur cette période</strong>
          <span>Aucun stationnement ni aucune infraction n'a été enregistré. Essayez une période plus longue ou un autre parking.</span>
        </div>
      )}

      <section className="ana-indicateurs" aria-label="Indicateurs clés">
        <article className="sta-carte ana-tuile ana-tuile--principale">
          <h2>Taux d'occupation moyen</h2>
          <p className="ana-chiffre ana-chiffre--hero">{pourcent(indicateurs.tauxOccupationMoyen)}</p>
          <p className="ana-detail">
            de jour comme de nuit (places occupées ou réservées), sur {indicateurs.places} places en service
          </p>
        </article>
        <article className="sta-carte ana-tuile">
          <h2>Pic d'affluence</h2>
          {indicateurs.pic ? (
            <>
              <p className="ana-chiffre">{pourcent(indicateurs.pic.tauxOccupation)}</p>
              <p className="ana-detail">
                {formatJourPic.format(new Date(indicateurs.pic.debut))} à {heureDuReleve(indicateurs.pic.debut)} ·{" "}
                {formatNombre.format(indicateurs.pic.placesOccupees)} places prises sur {indicateurs.places}
              </p>
            </>
          ) : (
            <p className="ana-chiffre ana-chiffre--vide">—</p>
          )}
        </article>
        <article className="sta-carte ana-tuile">
          <h2>Heure de pointe</h2>
          {indicateurs.heureDePointe != null ? (
            <>
              <p className="ana-chiffre">{tranche(indicateurs.heureDePointe)}</p>
              <p className="ana-detail">
                {pourcent(indicateurs.tauxOccupationHeureDePointe)} d'occupation en moyenne à cette heure
                {jourCharge && <> · jour le plus chargé : le {jourCharge.libelle}</>}
              </p>
            </>
          ) : (
            <p className="ana-chiffre ana-chiffre--vide">—</p>
          )}
        </article>
        <article className="sta-carte ana-tuile ana-tuile--large">
          <h2>Taux d'infractions</h2>
          <p className="ana-chiffre">
            {indicateurs.tauxInfractions == null ? "—" : formatNombre.format(indicateurs.tauxInfractions)}
            <small> pour 100 stationnements</small>
          </p>
          <p className="ana-detail">
            {indicateurs.infractions} {indicateurs.infractions > 1 ? "infractions" : "infraction"} ·{" "}
            {indicateurs.stationnements.toLocaleString("fr-FR")} stationnements · durée moyenne {duree(indicateurs.dureeMoyenneMinutes)}
          </p>
        </article>
      </section>

      <div className="ana-grille">
        <Graphique
          titre="Occupation par jour"
          sousTitre={
            jourPartiel
              ? "Taux d'occupation moyen de chaque journée · aujourd'hui en pointillés (journée en cours)"
              : "Taux d'occupation moyen de chaque journée"
          }
        >
          <Courbe
            donnees={jours}
            couleur={COULEURS.occupation}
            clePartielle={jourPartiel}
            description="Taux d'occupation moyen de chaque jour de la période."
          />
          <DonneesDuGraphique
            colonnes={["Jour", "Occupation", "Stationnements", "Infractions"]}
            lignes={tableau.parJour.map((j) => [formatJourLong.format(dateDuJour(j.date)), pourcent(j.tauxOccupation), j.stationnements, j.infractions])}
          />
        </Graphique>

        <Graphique
          titre="Affluence selon l'heure"
          sousTitre={
            indicateurs.heureDePointe != null
              ? `Occupation moyenne heure par heure · pointe à ${tranche(indicateurs.heureDePointe)}`
              : "Occupation moyenne heure par heure"
          }
        >
          <Colonnes
            donnees={heures}
            couleur={COULEURS.occupation}
            couleurAttenuee={COULEURS.occupationAttenuee}
            cleMiseEnAvant={indicateurs.heureDePointe}
            description="Taux d'occupation moyen pour chaque heure de la journée, de 0 h à 23 h."
          />
          <DonneesDuGraphique
            colonnes={["Heure", "Occupation moyenne"]}
            lignes={tableau.profilHoraire.map((h) => [tranche(h.heure), pourcent(h.tauxOccupation)])}
          />
        </Graphique>

        <Graphique
          titre="Infractions par jour"
          sousTitre={
            plusDInfractions && plusDInfractions.infractions > 0
              ? `Infractions relevées (hors annulées) · maximum le ${formatJourCourt.format(dateDuJour(plusDInfractions.date))}`
              : "Infractions relevées (hors annulées)"
          }
        >
          <Colonnes
            donnees={infractionsParJour}
            couleur={COULEURS.infractions}
            couleurAttenuee={COULEURS.infractionsAttenuee}
            cleMiseEnAvant={plusDInfractions && plusDInfractions.infractions > 0 ? plusDInfractions.date : undefined}
            pourcentage={false}
            description="Nombre d'infractions relevées chaque jour de la période."
          />
          <DonneesDuGraphique
            colonnes={["Jour", "Infractions", "Stationnements"]}
            lignes={tableau.parJour.map((j) => [formatJourLong.format(dateDuJour(j.date)), j.infractions, j.stationnements])}
          />
        </Graphique>

        <Graphique
          titre="Affluence selon le jour de la semaine"
          sousTitre={jourCharge ? `Occupation moyenne · le ${jourCharge.libelle} est le plus chargé` : "Occupation moyenne"}
        >
          <Colonnes
            donnees={semaine}
            couleur={COULEURS.occupation}
            couleurAttenuee={COULEURS.occupationAttenuee}
            cleMiseEnAvant={jourCharge?.jour}
            description="Taux d'occupation moyen pour chaque jour de la semaine, du lundi au dimanche."
          />
          <DonneesDuGraphique
            colonnes={["Jour", "Occupation moyenne"]}
            lignes={tableau.profilHebdomadaire.map((j) => [j.libelle, pourcent(j.tauxOccupation)])}
          />
        </Graphique>

        <Graphique titre="Occupation par zone" sousTitre="Taux d'occupation moyen, de la zone la plus occupée à la moins occupée">
          <Barres
            donnees={tableau.parZone.map((z) => ({
              cle: z.zoneId,
              libelle: parking ? `Zone ${z.code}` : `${z.parking} · zone ${z.code}`,
              detail: `${z.nom} · ${z.places} places · ${z.infractions} ${z.infractions > 1 ? "infractions" : "infraction"}`,
              valeur: z.tauxOccupation,
            }))}
            couleur={COULEURS.occupation}
            max={100}
            formater={pourcent}
          />
        </Graphique>

        <Graphique titre="Infractions par motif" sousTitre="Du motif le plus fréquent au moins fréquent">
          {tableau.parMotif.length === 0 ? (
            <p className="ctl-texte">Aucune infraction sur cette période.</p>
          ) : (
            <Barres
              donnees={tableau.parMotif.map((m) => ({
                cle: m.motif,
                libelle: MOTIFS[m.motif] ?? m.motif,
                detail: indicateurs.infractions ? `${Math.round((m.nombre * 100) / indicateurs.infractions)} % des infractions` : null,
                valeur: m.nombre,
              }))}
              couleur={COULEURS.infractions}
            />
          )}
        </Graphique>
      </div>
    </div>
  );
}

function Graphique({ titre, sousTitre, children }) {
  return (
    <section className="sta-carte ana-graphique">
      <header>
        <h2>{titre}</h2>
        <p>{sousTitre}</p>
      </header>
      {children}
    </section>
  );
}

const STYLES_ANALYTIQUE = `
  .ana-titre { display: flex; flex-direction: column; gap: 4px; }

  .ana-filtres { flex-direction: row; flex-wrap: wrap; align-items: flex-end; gap: 12px 16px; padding: 14px 16px; }
  .ana-periodes { display: flex; gap: 4px; padding: 4px; border-radius: 12px; background: ${theme.chip}; border: 1px solid ${theme.border}; }
  .ana-periodes button {
    cursor: pointer; min-height: 38px; padding: 0 12px; border: 0; border-radius: 9px; background: transparent;
    color: ${theme.muted}; font: inherit; font-size: 13.5px; font-weight: 700; white-space: nowrap;
  }
  .ana-periodes button:hover { color: ${theme.ink}; }
  .ana-periodes button[aria-pressed="true"] { background: ${theme.surface}; color: ${theme.ink}; box-shadow: 0 1px 4px rgba(18, 21, 28, 0.08); }
  .ana-periodes button:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 1px; }
  .ana-dates { display: flex; align-items: flex-end; gap: 8px; flex-wrap: wrap; }
  .ana-champ { display: flex; flex-direction: column; gap: 4px; min-width: 0; }
  .ana-champ > span { font-size: 12.5px; font-weight: 700; color: ${theme.muted}; }
  .ana-champ input, .ana-champ select {
    box-sizing: border-box; min-height: 44px; padding: 0 10px; border-radius: 10px; border: 1px solid ${theme.borderStrong};
    background: ${theme.surface}; color: ${theme.ink}; font-family: inherit; font-size: 14px; font-weight: 600;
  }
  .ana-champ input:focus-visible, .ana-champ select:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .ana-parking { flex: 1 1 200px; }
  .ana-parking select { width: 100%; }
  .ana-dates .sta-bouton { min-height: 44px; }

  .ana-erreur { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
  .ana-attente { padding: 24px 0; text-align: center; }
  .ana-contenu { display: flex; flex-direction: column; gap: 14px; transition: opacity 0.15s ease; }
  .ana-contenu[aria-busy="true"] { opacity: 0.6; }
  .ana-periode { margin: 0; display: flex; flex-direction: column; gap: 2px; }
  .ana-periode strong { font-size: 15px; font-weight: 800; }
  .ana-periode strong::first-letter { text-transform: uppercase; }
  .ana-periode span { font-size: 13px; color: ${theme.muted}; }
  .ana-vide { gap: 4px; background: ${theme.stat}; }
  .ana-vide span { font-size: 14px; color: ${theme.muted}; }

  .ana-indicateurs { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
  .ana-tuile { gap: 6px; padding: 16px; }
  .ana-tuile h2 { margin: 0; font-size: 13px; font-weight: 700; color: ${theme.muted}; }
  .ana-chiffre { margin: 0; font-size: 22px; font-weight: 800; line-height: 1.1; font-variant-numeric: tabular-nums; }
  .ana-chiffre small { font-size: 13px; font-weight: 700; color: ${theme.muted}; }
  .ana-chiffre--hero { font-size: 40px; letter-spacing: -0.02em; }
  .ana-chiffre--vide { color: ${theme.mutedLight}; }
  .ana-detail { margin: 0; font-size: 13px; line-height: 1.4; color: ${theme.muted}; }
  .ana-tuile--principale, .ana-tuile--large { grid-column: 1 / -1; }

  .ana-grille { display: grid; grid-template-columns: minmax(0, 1fr); gap: 14px; }
  .ana-graphique { gap: 12px; min-width: 0; }
  .ana-graphique header { display: flex; flex-direction: column; gap: 2px; }
  .ana-graphique h2 { margin: 0; font-size: 16px; font-weight: 800; }
  .ana-graphique header p { margin: 0; font-size: 13px; color: ${theme.muted}; }

  @media (min-width: 900px) {
    .ana-indicateurs { grid-template-columns: 1.3fr 1fr 1fr 1fr; }
    .ana-tuile--principale, .ana-tuile--large { grid-column: auto; }
    .ana-chiffre { font-size: 26px; }
    .ana-chiffre--hero { font-size: 48px; }
    .ana-grille { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  }
`;
