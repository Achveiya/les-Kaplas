/**
 * Historique d'une place (US12), en bas de l'écran « Suivi de l'occupation » quand un parking est choisi.
 * - Le choix de la place, rangées par zone (GET /api/parkings/{id}/zones puis /api/zones/{id}/places).
 * - Trois chiffres clés sur la période : statut actuel, part du temps où la place était prise, nombre de
 *   stationnements et leur durée moyenne.
 * - La frise : une ligne par jour, de 0 h à 24 h, colorée selon le statut de la place
 *   (GET /api/gestionnaire/places/{id}/historique). Le détail est aussi dans le tableau « Voir les changements ».
 *
 * La période est celle de l'écran, 31 jours au plus : au-delà, le serveur répond PERIODE_TROP_LONGUE.
 */
import React, { useEffect, useMemo, useState } from "react";
import { fetchPlaces, fetchZones } from "../api";
import { fetchHistoriquePlace } from "../occupation";
import { theme } from "../theme";

/** Statuts d'une place (StatutPlace côté serveur), dans l'ordre de la légende ; null : avant le premier changement. */
const STATUTS = [
  { cle: "OCCUPEE", libelle: "Occupée", couleur: theme.danger },
  { cle: "RESERVEE", libelle: "Réservée", couleur: theme.warning },
  { cle: "LIBRE", libelle: "Libre", couleur: theme.planLibreBord },
  { cle: "HORS_SERVICE", libelle: "Hors service", couleur: theme.disabled },
  { cle: null, libelle: "Inconnu" },
];
const statut = (cle) => STATUTS.find((s) => s.cle === cle);

const TYPES = { PMR: "PMR", ELECTRIQUE: "électrique", MOTO: "moto" };
const HEURES_FRISE = [0, 6, 12, 18, 24];

const formatTaux = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 1 });
const formatJour = new Intl.DateTimeFormat("fr-FR", { weekday: "short", day: "2-digit", month: "2-digit" });
const formatHeure = new Intl.DateTimeFormat("fr-FR", { hour: "2-digit", minute: "2-digit" });

/** "2026-10-19" -> minuit ce jour-là, heure locale. */
function minuit(jour) {
  const [annee, mois, date] = jour.split("-").map(Number);
  return new Date(annee, mois - 1, date);
}

/** 45 -> "45 min", 125 -> "2 h 05", 1500 -> "1 j 1 h" */
function duree(minutes) {
  if (minutes < 60) return `${minutes} min`;
  if (minutes < 1440) return `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
  const heures = Math.floor((minutes % 1440) / 60);
  return `${Math.floor(minutes / 1440)} j${heures ? ` ${heures} h` : ""}`;
}

/** "jeu. 22/10 08:00", ou "08:00" si c'est le même jour que `reference`. */
function moment(date, reference) {
  const memeJour = reference && date.toDateString() === reference.toDateString();
  return memeJour ? formatHeure.format(date) : `${formatJour.format(date)} ${formatHeure.format(date)}`;
}

export default function HistoriquePlace({ parkingId, placeId, du, au, onChoisirPlace }) {
  const [zones, setZones] = useState(null);
  const [donnees, setDonnees] = useState(null);
  const [chargement, setChargement] = useState(false);
  const [erreur, setErreur] = useState(null);

  // Les places du parking, rangées par zone.
  useEffect(() => {
    let annule = false;
    setZones(null);
    fetchZones(parkingId)
      .then((liste) => Promise.all(liste.map((zone) => fetchPlaces(zone.id).then((places) => ({ ...zone, places })))))
      .then((liste) => !annule && setZones(liste))
      .catch(() => !annule && setZones([]));
    return () => {
      annule = true;
    };
  }, [parkingId]);

  useEffect(() => {
    if (!placeId) {
      setDonnees(null);
      setErreur(null);
      return undefined;
    }
    let annule = false;
    setChargement(true);
    setErreur(null);
    fetchHistoriquePlace(placeId, { du, au })
      .then((resultat) => !annule && setDonnees(resultat))
      .catch((echec) => {
        if (annule) return;
        setDonnees(null);
        setErreur(echec);
      })
      .finally(() => !annule && setChargement(false));
    return () => {
      annule = true;
    };
  }, [placeId, du, au]);

  // Une place d'un autre parking (adresse modifiée à la main) n'est pas affichée.
  const affichees = donnees && String(donnees.parkingId) === String(parkingId) ? donnees : null;

  return (
    <section className="sta-carte hpl" aria-labelledby="hpl-titre">
      <style>{STYLES_HISTORIQUE_PLACE}</style>
      <div className="hpl-tete">
        <div>
          <h3 id="hpl-titre" className="hpl-titre">
            Historique d'une place
          </h3>
          <p className="hpl-texte">Quand la place a été prise ou libérée, jour par jour.</p>
        </div>
        <label className="suo-champ hpl-choix">
          <span>Place</span>
          <select value={placeId} onChange={(e) => onChoisirPlace(e.target.value)} disabled={!zones}>
            <option value="">{zones ? "Choisir une place" : "Chargement..."}</option>
            {(zones ?? []).map((zone) => (
              <optgroup key={zone.id} label={`Zone ${zone.code} · niveau ${zone.niveau}`}>
                {zone.places.map((place) => (
                  <option key={place.id} value={place.id}>
                    {place.numero}
                    {TYPES[place.type] ? ` (${TYPES[place.type]})` : ""}
                  </option>
                ))}
              </optgroup>
            ))}
          </select>
        </label>
      </div>

      {erreur && (
        <p role="alert" className="ctl-erreur">
          {erreur.message}
        </p>
      )}

      {!placeId && !erreur && (
        <div className="suo-vide" role="status">
          <strong>Aucune place choisie</strong>
          <span>Choisissez une place pour voir ses arrivées et départs sur la période.</span>
        </div>
      )}

      {placeId && !affichees && !erreur && <div className="sta-squelette" role="status" aria-label="Chargement de l'historique" style={{ height: 240, borderRadius: 14 }} />}

      {affichees && (
        <div className={chargement ? "suo-contenu suo-contenu--charge" : "suo-contenu"} aria-busy={chargement}>
          <div className="suo-chiffres">
            <div className="hpl-chiffre">
              <span>Place {affichees.numero}</span>
              <strong>
                <i className="hpl-pastille" style={{ background: statut(affichees.statutActuel).couleur }} aria-hidden="true" />
                {statut(affichees.statutActuel).libelle}
              </strong>
              <small>
                statut actuel · zone {affichees.zone}, niveau {affichees.niveau}
              </small>
            </div>
            <div className="hpl-chiffre">
              <span>Taux d'occupation</span>
              <strong>{affichees.tauxOccupation == null ? "–" : `${formatTaux.format(affichees.tauxOccupation)} %`}</strong>
              <small>du temps en service, occupée ou réservée</small>
            </div>
            <div className="hpl-chiffre">
              <span>Stationnements</span>
              <strong>{affichees.occupations}</strong>
              <small>
                {affichees.dureeMoyenneOccupationMinutes == null
                  ? "aucun sur la période"
                  : `${duree(affichees.dureeMoyenneOccupationMinutes)} en moyenne`}
              </small>
            </div>
          </div>
          <Frise donnees={affichees} />
          <TableauChangements donnees={affichees} />
        </div>
      )}
    </section>
  );
}

/** Une ligne par jour de la période, de 0 h à 24 h : chaque période de statut y est un segment coloré. */
function Frise({ donnees }) {
  const jours = useMemo(() => {
    const liste = [];
    const dernier = minuit(donnees.au);
    for (let jour = minuit(donnees.du); jour <= dernier; jour = new Date(jour.getFullYear(), jour.getMonth(), jour.getDate() + 1)) {
      const debut = jour.getTime();
      const fin = new Date(jour.getFullYear(), jour.getMonth(), jour.getDate() + 1).getTime();
      const segments = donnees.periodes
        .map((p) => ({ ...p, de: Math.max(debut, new Date(p.debut).getTime()), a: Math.min(fin, new Date(p.fin).getTime()) }))
        .filter((p) => p.a > p.de)
        .map((p) => ({ ...p, gauche: ((p.de - debut) / (fin - debut)) * 100, largeur: ((p.a - p.de) / (fin - debut)) * 100 }));
      liste.push({ jour, segments });
    }
    return liste;
  }, [donnees]);

  return (
    <div className="hpl-frise">
      <div className="hpl-legende" aria-hidden="true">
        {STATUTS.map((s) => (
          <span key={s.libelle}>
            <i className={s.cle ? "hpl-pastille" : "hpl-pastille hpl-inconnu"} style={s.cle ? { background: s.couleur } : undefined} />
            {s.libelle}
          </span>
        ))}
      </div>
      <div className="hpl-ligne hpl-ligne--heures" aria-hidden="true">
        <span />
        <div className="hpl-heures">
          {HEURES_FRISE.map((h) => (
            <span key={h} style={{ left: `${(h / 24) * 100}%` }}>
              {h} h
            </span>
          ))}
        </div>
      </div>
      <ul className="hpl-jours" aria-label="Statut de la place jour par jour (détail dans « Voir les changements »)">
        {jours.map(({ jour, segments }) => (
          <li key={jour.getTime()} className="hpl-ligne">
            <span className="hpl-jour">{formatJour.format(jour)}</span>
            <div className="hpl-barre">
              {HEURES_FRISE.slice(1, -1).map((h) => (
                <i key={h} className="hpl-repere" style={{ left: `${(h / 24) * 100}%` }} aria-hidden="true" />
              ))}
              {segments.map((s) => (
                <i
                  key={s.debut}
                  className={s.statut ? "hpl-segment" : "hpl-segment hpl-inconnu"}
                  style={{ left: `${s.gauche}%`, width: `${s.largeur}%`, background: statut(s.statut).couleur }}
                  title={`${statut(s.statut).libelle} · ${formatHeure.format(new Date(s.de))} – ${formatHeure.format(new Date(s.a))} (${duree(s.minutes)} en tout)`}
                />
              ))}
            </div>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** Les périodes de statut, pour lire l'historique sans la frise. */
function TableauChangements({ donnees }) {
  return (
    <details className="sta-carte suo-donnees">
      <summary>Voir les changements ({donnees.periodes.length} périodes)</summary>
      <div className="suo-tableau">
        <table>
          <thead>
            <tr>
              <th scope="col">Du</th>
              <th scope="col">Au</th>
              <th scope="col">Statut</th>
              <th scope="col">Durée</th>
            </tr>
          </thead>
          <tbody>
            {donnees.periodes.map((p) => {
              const debut = new Date(p.debut);
              return (
                <tr key={p.debut}>
                  <th scope="row">{moment(debut)}</th>
                  <td>{moment(new Date(p.fin), debut)}</td>
                  <td>{statut(p.statut).libelle}</td>
                  <td>{duree(p.minutes)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </details>
  );
}

const STYLES_HISTORIQUE_PLACE = `
  .hpl { gap: 14px; padding: 16px; }
  .hpl-tete { display: flex; flex-direction: column; gap: 12px; }
  .hpl-titre { margin: 0; font-size: 15px; font-weight: 800; }
  .hpl-texte { margin: 2px 0 0; font-size: 13px; color: ${theme.muted}; }
  .hpl-choix { max-width: 320px; }

  .hpl-chiffre { display: flex; flex-direction: column; gap: 2px; padding: 12px 14px; border-radius: 12px; background: ${theme.stat}; }
  .hpl-chiffre span { font-size: 13px; font-weight: 700; color: ${theme.muted}; }
  .hpl-chiffre strong { display: flex; align-items: center; gap: 8px; font-size: 24px; font-weight: 800; line-height: 1.2; color: ${theme.ink}; }
  .hpl-chiffre small { font-size: 12.5px; color: ${theme.muted}; }

  .hpl-pastille { display: inline-block; flex: none; width: 10px; height: 10px; border-radius: 3px; }
  .hpl-inconnu { background: repeating-linear-gradient(45deg, ${theme.border}, ${theme.border} 3px, ${theme.surface} 3px, ${theme.surface} 6px) !important; }

  .hpl-frise { display: flex; flex-direction: column; gap: 6px; }
  .hpl-legende { display: flex; flex-wrap: wrap; gap: 6px 14px; margin-bottom: 4px; font-size: 12.5px; color: ${theme.muted}; }
  .hpl-legende span { display: inline-flex; align-items: center; gap: 6px; }
  .hpl-legende .hpl-inconnu { border: 1px solid ${theme.borderStrong}; box-sizing: border-box; }
  .hpl-jours { display: flex; flex-direction: column; gap: 4px; margin: 0; padding: 0; list-style: none; max-height: 420px; overflow-y: auto; }
  .hpl-ligne { display: grid; grid-template-columns: 74px minmax(0, 1fr); align-items: center; gap: 8px; }
  .hpl-jour { font-size: 12px; font-weight: 600; color: ${theme.muted}; font-variant-numeric: tabular-nums; white-space: nowrap; }
  .hpl-heures { position: relative; height: 14px; }
  .hpl-heures span { position: absolute; transform: translateX(-50%); font-size: 11px; color: ${theme.muted}; white-space: nowrap; }
  .hpl-heures span:first-child { transform: none; }
  .hpl-heures span:last-child { transform: translateX(-100%); }
  .hpl-barre { position: relative; height: 18px; border-radius: 4px; background: ${theme.chip}; overflow: hidden; }
  .hpl-segment { position: absolute; top: 0; bottom: 0; }
  .hpl-repere { position: absolute; top: 0; bottom: 0; width: 1px; background: ${theme.surface}; z-index: 1; opacity: 0.7; }

  @media (min-width: 900px) {
    .hpl-tete { flex-direction: row; align-items: flex-end; justify-content: space-between; }
    .hpl-choix { width: 260px; }
    .hpl-ligne { grid-template-columns: 90px minmax(0, 1fr); }
  }
`;
