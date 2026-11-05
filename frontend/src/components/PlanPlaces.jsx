/**
 * Plan des places d'un parking : grille des places, onglets de niveau et bouton "Choisir cette place".
 * Utilisé par l'écran « Choisir une place » (ChoisirPlace.jsx), qui y ajoute ses couleurs.
 *
 * La grille de places colorées selon leur état reprend le concept du prototype d'Achveiya
 * (demo/plan-parking/), branché ici sur les données réelles de l'API.
 */
import React, { useMemo } from "react";
import { Link } from "react-router-dom";
import { theme } from "../theme";

export const POLICE = "-apple-system, Segoe UI, Roboto, Arial, sans-serif";
/** Nombre de places par rangée quand les places n'ont pas de position sur le plan. */
const PLACES_PAR_RANGEE = 5;
/** Plan affiché pendant le chargement : deux rangées de cases grises. */
const RANGEES_SQUELETTE = 2;

/** Onglets en pastilles : les niveaux du parking, avec leur nombre de places libres. */
export function Onglets({ label, options, actif, onChoisir }) {
  return (
    <div className="fiche-zones" role="group" aria-label={label}>
      {options.map((option) => (
        <button key={option.cle} onClick={() => onChoisir(option.cle)} aria-pressed={option.cle === actif} className="fiche-zone">
          {option.libelle}
          <span className="fiche-zone-compteur">
            {option.nbLibres} libre{option.nbLibres > 1 ? "s" : ""}
          </span>
        </button>
      ))}
    </div>
  );
}

/**
 * Plan d'une zone : les places gardent leur rangée et leur colonne réelles (positionX / positionY),
 * et les rangées sont séparées deux à deux par une allée de circulation, comme dans le parking.
 */
export function PlanZone({ places, placeId, maPlaceId, placeReserveeId, zone, enChargement, onChoisir, sansCadre }) {
  const { colonnes, rangees, cases } = useMemo(() => disposerPlaces(places), [places]);

  // Lignes de la grille : chaque rangée de places, avec une allée après une rangée sur deux.
  const lignes = [];
  for (let r = 0; r < rangees; r++) {
    lignes.push({ type: "rangee", rangee: r });
    if (r % 2 === 0) lignes.push({ type: "allee", cle: `allee-${r}` });
  }
  const ligneDeRangee = (r) => lignes.findIndex((l) => l.type === "rangee" && l.rangee === r) + 1;

  const grille = (
    <div
      className="fiche-grille"
      role="group"
      aria-label={zone ? `Places de la zone ${zone.code}, niveau ${zone.niveau}` : "Places de la zone"}
      style={{ "--colonnes": colonnes }}
    >
      {lignes.map(
        (ligne, i) =>
          ligne.type === "allee" && (
            <div key={ligne.cle} className="fiche-allee" aria-hidden="true" style={{ gridRow: i + 1 }}>
              <span>Allée</span>
            </div>
          )
      )}
      {cases.map(({ place, colonne, rangee }) => (
        <CasePlace
          key={place.id}
          place={place}
          active={place.id === placeId}
          mienne={place.id === maPlaceId}
          reservee={place.id === placeReserveeId}
          onClick={() => onChoisir(place.id)}
          style={{ gridColumn: colonne + 1, gridRow: ligneDeRangee(rangee) }}
        />
      ))}
    </div>
  );

  // sansCadre : la grille est posée dans un plan déjà encadré, qui réunit plusieurs zones (ChoisirPlace).
  if (sansCadre) return grille;
  return (
    <div className="fiche-plan" style={{ opacity: enChargement ? 0.55 : 1 }}>
      {grille}
    </div>
  );
}

/** `mienne` : la place du stationnement en cours du conducteur ; `reservee` : celle qu'il a réservée (US5). */
function CasePlace({ place, active, mienne, reservee, onClick, style }) {
  const aMoi = mienne || reservee;
  const libre = place.statut === "LIBRE" && !aMoi;
  const etat = aMoi ? "mienne" : !libre ? "occupee" : active ? "active" : "libre";
  const precision = place.type === "STANDARD" ? "" : `, ${formatType(place.type)}`;
  const indisponible = place.statut === "RESERVEE" ? "réservée" : place.statut === "HORS_SERVICE" ? "hors service" : "occupée";
  const libelleEtat = mienne ? "votre place" : reservee ? "réservée pour vous" : !libre ? indisponible : active ? "libre, sélectionnée" : "libre";

  return (
    <button
      disabled={!libre}
      onClick={onClick}
      aria-pressed={libre ? active : undefined}
      aria-label={`Place ${place.numero}, ${libelleEtat}${precision}`}
      className={`fiche-place fiche-place--${etat}`}
      style={style}
    >
      <span className="fiche-place-icone" aria-hidden="true">
        {mienne ? (
          <span className="fiche-place-vous">Vous</span>
        ) : reservee ? (
          <span className="fiche-place-vous">Réservée</span>
        ) : !libre ? (
          <VoitureIcon />
        ) : place.type === "PMR" ? (
          <PmrIcon />
        ) : place.type === "ELECTRIQUE" ? (
          <EclairIcon />
        ) : null}
      </span>
      <span className="fiche-place-numero">{place.numero}</span>
    </button>
  );
}

/**
 * Une seule action pour la place choisie : « Maintenant » (on se gare et on paie tout de suite, US2) ou « Plus tard »
 * (on réserve et on paie le créneau, US5). Un seul bouton « Réserver » au lieu de deux boutons à expliquer.
 */
export function ActionPlace({ place, compact }) {
  const [quand, setQuand] = React.useState("maintenant");
  const lien = quand === "maintenant" ? `/paiement?placeId=${place.id}` : `/reservation?placeId=${place.id}`;
  return (
    <div className={compact ? "fiche-action fiche-action--compact" : "fiche-action"}>
      <div className="fiche-quand" role="radiogroup" aria-label="Quand vous garez-vous ?">
        {[["maintenant", "Maintenant"], ["plus-tard", "Plus tard"]].map(([cle, libelle]) => (
          <button key={cle} type="button" role="radio" aria-checked={quand === cle} onClick={() => setQuand(cle)}>
            {libelle}
          </button>
        ))}
      </div>
      <Link to={lien} className="fiche-bouton-choisir">
        Réserver
      </Link>
    </div>
  );
}

export function PlanSquelette() {
  return (
    <div className="fiche-plan" role="status" aria-label="Chargement du plan de la zone">
      <div className="fiche-grille" style={{ "--colonnes": PLACES_PAR_RANGEE }}>
        {Array.from({ length: RANGEES_SQUELETTE * PLACES_PAR_RANGEE }, (_, i) => (
          <div
            key={i}
            className="fiche-place fiche-squelette"
            style={{ gridColumn: (i % PLACES_PAR_RANGEE) + 1, gridRow: i < PLACES_PAR_RANGEE ? 1 : 3 }}
          />
        ))}
        <div className="fiche-allee" aria-hidden="true" style={{ gridRow: 2 }} />
      </div>
    </div>
  );
}

/** Les icônes des places prennent la couleur du texte de leur conteneur (currentColor). */
export function PmrIcon() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="10" cy="4" r="1.8" fill="currentColor" stroke="none" />
      <path d="M10 8v6h5.5l2.5 5" />
      <path d="M10 10.5h4.5" />
      <path d="M7.5 11.5a5.5 5.5 0 1 0 7.2 7" />
    </svg>
  );
}

export function EclairIcon() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
      <path d="M13.5 2 5 13.5h5.5L9.5 22 19 10h-6l.5-8Z" />
    </svg>
  );
}

/** Voiture vue du dessus, pour les places occupées. */
function VoitureIcon() {
  return (
    <svg width="18" height="26" viewBox="0 0 18 26" fill="none" aria-hidden="true">
      <rect x="2" y="1" width="14" height="24" rx="5" fill="currentColor" />
      <rect x="4.5" y="6" width="9" height="5" rx="1.5" fill="#FFFFFF" opacity="0.75" />
      <rect x="4.5" y="16.5" width="9" height="3.5" rx="1.2" fill="#FFFFFF" opacity="0.55" />
    </svg>
  );
}

/**
 * Range les places sur une grille d'après leur position sur le plan : une colonne par positionX,
 * une rangée par positionY. Sans position, les places sont rangées dans l'ordre, par rangées de cinq.
 */
export function disposerPlaces(places) {
  const positionnees = places.every((p) => p.positionX != null && p.positionY != null);
  if (!positionnees) {
    return {
      colonnes: Math.min(PLACES_PAR_RANGEE, places.length),
      rangees: Math.ceil(places.length / PLACES_PAR_RANGEE),
      cases: places.map((place, i) => ({ place, colonne: i % PLACES_PAR_RANGEE, rangee: Math.floor(i / PLACES_PAR_RANGEE) })),
    };
  }
  const xs = [...new Set(places.map((p) => p.positionX))].sort((a, b) => a - b);
  const ys = [...new Set(places.map((p) => p.positionY))].sort((a, b) => a - b);
  return {
    colonnes: xs.length,
    rangees: ys.length,
    cases: places.map((place) => ({ place, colonne: xs.indexOf(place.positionX), rangee: ys.indexOf(place.positionY) })),
  };
}

/**
 * Styles de l'écran : les survols, le focus clavier, les transitions et les tailles selon la largeur d'écran
 * ne peuvent pas s'écrire en styles en ligne.
 */
export const STYLES_FICHE = `
  .fiche-zones { display: flex; gap: 8px; margin-bottom: 12px; overflow-x: auto; padding: 2px; scrollbar-width: none; }
  .fiche-zones::-webkit-scrollbar { display: none; }
  .fiche-zone {
    flex-shrink: 0; display: flex; align-items: center; gap: 8px; cursor: pointer;
    min-height: 44px; padding: 0 8px 0 16px; border-radius: 999px;
    font: 700 13px ${POLICE}; color: ${theme.ink};
    background: ${theme.surface}; border: 1px solid ${theme.borderStrong};
    transition: background 0.15s ease, color 0.15s ease, border-color 0.15s ease;
  }
  .fiche-zone:hover { border-color: ${theme.accent}; }
  .fiche-zone[aria-pressed="true"] { background: ${theme.accent}; border-color: ${theme.accent}; color: #FFFFFF; }
  .fiche-zone-compteur { padding: 4px 9px; border-radius: 999px; background: ${theme.chip}; color: ${theme.muted}; font-size: 12px; }
  .fiche-zone[aria-pressed="true"] .fiche-zone-compteur { background: rgba(255, 255, 255, 0.2); color: #FFFFFF; }

  .fiche-plan { overflow-x: auto; padding: 12px; border-radius: 12px; background: ${theme.map}; transition: opacity 0.2s ease; }
  .fiche-grille {
    display: grid; gap: 8px; justify-content: center;
    grid-template-columns: repeat(var(--colonnes), minmax(52px, 96px));
  }
  .fiche-allee {
    grid-column: 1 / -1; height: 30px; border-radius: 8px; background: ${theme.road};
    display: flex; align-items: center; justify-content: center; position: relative;
    font-size: 10.5px; font-weight: 700; letter-spacing: 0.08em; text-transform: uppercase; color: ${theme.muted};
  }
  .fiche-zone-titre { margin: 14px 0 8px; font-size: 12px; font-weight: 700; letter-spacing: 0.06em; text-transform: uppercase; color: ${theme.muted}; }
  .fiche-zone-titre:first-child { margin-top: 0; }
  .fiche-allee::before {
    content: ""; position: absolute; left: 12px; right: 12px; top: 50%;
    border-top: 2px dashed ${theme.borderStrong};
  }
  .fiche-allee span { position: relative; padding: 0 10px; background: ${theme.road}; }

  .fiche-place {
    height: 60px; padding: 0; border-radius: 10px; border-width: 2px; border-style: solid;
    display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 2px;
    font: 700 13px ${POLICE};
    transition: background 0.18s ease, border-color 0.18s ease, color 0.18s ease, box-shadow 0.18s ease, transform 0.18s ease;
  }
  .fiche-place-icone { height: 14px; display: flex; align-items: center; }
  .fiche-place-icone:empty { display: none; }
  .fiche-place-vous { font-size: 0.62em; font-weight: 700; letter-spacing: 0.06em; text-transform: uppercase; }
  .fiche-place--libre { background: ${theme.surface}; border-color: ${theme.placeLibreBorder}; color: ${theme.accent}; cursor: pointer; }
  .fiche-place--active {
    background: ${theme.accent}; border-color: ${theme.accent}; color: #FFFFFF; cursor: pointer;
    box-shadow: 0 6px 14px rgba(29, 111, 224, 0.35); transform: translateY(-2px);
  }
  .fiche-place--occupee { background: ${theme.chip}; border-color: ${theme.borderStrong}; color: ${theme.muted}; cursor: not-allowed; }
  .fiche-place--occupee .fiche-place-icone { color: ${theme.placeOccupee}; }
  .fiche-place--mienne { background: ${theme.successText}; border-color: ${theme.successText}; color: #FFFFFF; cursor: default; }
  .fiche-place--mienne .fiche-place-icone { color: rgba(255, 255, 255, 0.55); }
  /* Le numéro garde la même taille sur toutes les cases : c'est l'icône qui s'adapte, pas le texte. */
  .fiche-place:disabled .fiche-place-icone, .fiche-place:disabled .fiche-place-icone svg { height: 18px; width: auto; }
  .fiche-place:focus-visible, .fiche-zone:focus-visible, .fiche-bouton-choisir:focus-visible {
    outline: 3px solid ${theme.ink}; outline-offset: 2px;
  }
  @media (hover: hover) {
    .fiche-place--libre:hover {
      border-color: ${theme.accent}; transform: translateY(-2px); box-shadow: 0 6px 14px rgba(18, 21, 28, 0.12);
    }
    .fiche-bouton-choisir:hover { filter: brightness(0.93); }
  }

  .fiche-action { display: flex; flex-direction: column; gap: 10px; }
  .fiche-action--compact { flex-direction: row; align-items: stretch; }
  .fiche-action--compact .fiche-bouton-choisir { flex: 1; }
  .fiche-quand { display: grid; grid-template-columns: 1fr 1fr; padding: 3px; border-radius: 10px; background: ${theme.chip}; }
  .fiche-quand button {
    border: 0; background: none; padding: 9px 12px; border-radius: 8px; cursor: pointer;
    font: inherit; font-size: 14px; font-weight: 600; color: ${theme.muted};
  }
  .fiche-quand button[aria-checked="true"] { background: ${theme.surface}; color: ${theme.ink}; box-shadow: 0 1px 2px rgba(18, 21, 28, 0.08); }
  .fiche-quand button:focus-visible { outline: 2px solid ${theme.ink}; outline-offset: 1px; }
  .fiche-bouton-reserver {
    display: block; text-align: center; padding: 15px 16px; border-radius: 12px; box-sizing: border-box;
    background: ${theme.surface}; border: 1px solid ${theme.borderStrong}; color: ${theme.ink};
    font-size: 15px; font-weight: 700; text-decoration: none; transition: border-color 0.15s ease;
  }
  .fiche-bouton-reserver:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  @media (hover: hover) { .fiche-bouton-reserver:hover { border-color: ${theme.accent}; } }

  .fiche-bouton-choisir {
    display: block; text-align: center; padding: 16px; border-radius: 12px;
    background: ${theme.accent}; color: #FFFFFF; font-size: 15px; font-weight: 700; text-decoration: none;
    transition: filter 0.15s ease;
  }

  .fiche-squelette { border: none; background: ${theme.chip}; animation: fiche-squelette 1.2s ease-in-out infinite; }
  .fiche-plan .fiche-squelette { background: ${theme.surface}; }
  @keyframes fiche-squelette { 50% { opacity: 0.45; } }

  /* Tablette : cases plus grandes. */
  @media (min-width: 600px) {
    .fiche-plan { padding: 20px; }
    .fiche-grille { gap: 12px; }
    .fiche-place { height: 76px; font-size: 14px; }
    .fiche-allee { height: 36px; }
  }

  /* Ordinateur */
  @media (min-width: 900px) {
    .fiche-zones { margin-bottom: 16px; }
    .fiche-plan { padding: 28px 24px; }
    .fiche-grille { gap: 14px; }
    .fiche-place { height: 84px; font-size: 15px; }
    .fiche-allee { height: 44px; }
  }

  @media (prefers-reduced-motion: reduce) {
    .fiche-place, .fiche-zone, .fiche-plan { transition: none; }
    .fiche-place--active, .fiche-place--libre:hover { transform: none; }
    .fiche-squelette { animation: none; }
  }
`;

export function formatType(type) {
  const noms = { STANDARD: "Standard", PMR: "PMR", ELECTRIQUE: "Électrique", MOTO: "Moto" };
  return noms[type] ?? type;
}

const formatDecimal = new Intl.NumberFormat("fr-FR", { minimumFractionDigits: 1, maximumFractionDigits: 2 });
const formatEuros = new Intl.NumberFormat("fr-FR", { style: "currency", currency: "EUR" });

export function formatMetres(valeur) {
  return `${formatDecimal.format(valeur)} m`;
}

export function formatTarif(valeur) {
  return formatEuros.format(valeur);
}
