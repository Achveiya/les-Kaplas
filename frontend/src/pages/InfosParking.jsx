/**
 * Écran : Infos du parking
 * User Story : US1 – Localiser une place (bouton "Infos parking" de la carte)
 *              US3 – Voir les dimensions des places
 * Responsable : Mélissa Tefit
 *
 * Présente un parking avant de choisir une place : adresse, disponibilité par niveau, caractéristiques
 * (places PMR, recharge électrique, hauteur maximale, dimensions), exemples de tarifs et situation sur la carte.
 * Tout ce qui est affiché vient des données de l'API : GET /api/parkings/{id} (nom, adresse, position, tarif),
 * GET /api/parkings/{id}/zones (niveaux et places libres) et GET /api/zones/{id}/places (types et dimensions).
 *
 * "Choisir une place" mène au plan du parking (ChoisirPlace.jsx), où la place se choisit avant le paiement.
 *
 * Adresse de l'écran : /infos-parking/{id} (l'ancienne adresse /fiche-place/{id} y redirige).
 *
 * Mise en page : deux colonnes sur ordinateur (le parking à gauche, les tarifs et la carte à droite) ;
 * une colonne sur téléphone / tablette, avec le bouton fixé en bas de l'écran.
 */
import React, { useEffect, useMemo, useRef, useState } from "react";
import { Link, useParams } from "react-router-dom";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { fetchParking, fetchPlaces, fetchZones } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import { theme, disponibiliteColor } from "../theme";

const POLICE = "-apple-system, Segoe UI, Roboto, Arial, sans-serif";
/** Durées des exemples de tarifs, en minutes : les mêmes que sur l'écran de paiement. */
const DUREES_EXEMPLES_MIN = [30, 60, 120, 180];
/** Délai de l'alerte avant expiration (le même que SEUIL_ALERTE_MIN de StationnementActif.jsx). */
const MINUTES_ALERTE = 10;
const TUILES_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
const TUILES_ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">OpenStreetMap</a> contributors';
const NOMS_TYPES = { STANDARD: "Places standard", PMR: "Places PMR", ELECTRIQUE: "Places avec recharge électrique", MOTO: "Places moto" };

const formatDecimal = new Intl.NumberFormat("fr-FR", { minimumFractionDigits: 1, maximumFractionDigits: 2 });
const formatEuros = new Intl.NumberFormat("fr-FR", { style: "currency", currency: "EUR" });
const metres = (valeur) => `${formatDecimal.format(valeur)} m`;
const pluriel = (nombre) => (nombre > 1 ? "s" : "");

export default function InfosParking() {
  const { parkingId } = useParams();

  const [parking, setParking] = useState(null);
  /** Zones du parking avec leurs places : [{ zone, places }], du niveau le plus haut au plus bas. */
  const [zones, setZones] = useState([]);
  const [erreur, setErreur] = useState(null);

  // Le parking, ses zones, puis les places de chaque zone (pour les types et les dimensions).
  useEffect(() => {
    let annule = false;
    setParking(null);
    setErreur(null);

    Promise.all([fetchParking(parkingId), fetchZones(parkingId)])
      .then(async ([parkingData, zonesData]) => {
        const ordonnees = [...zonesData].sort((a, b) => b.niveau - a.niveau || a.code.localeCompare(b.code));
        const avecPlaces = await Promise.all(ordonnees.map(async (zone) => ({ zone, places: await fetchPlaces(zone.id) })));
        if (annule) return;
        setParking(parkingData);
        setZones(avecPlaces);
      })
      .catch(() => {
        if (!annule) setErreur("Impossible de charger ce parking.");
      });

    return () => {
      annule = true;
    };
  }, [parkingId]);

  const resume = useMemo(() => resumerPlaces(zones.flatMap((z) => z.places)), [zones]);

  if (erreur) {
    return (
      <Page>
        <FilAriane />
        <div role="alert" className="parc-carte parc-message">
          <strong>{erreur}</strong>
          <Link to="/">Retour à la carte</Link>
        </div>
      </Page>
    );
  }

  if (!parking) {
    return (
      <Page>
        <FilAriane />
        <div role="status" aria-label="Chargement du parking" className="parc-colonnes">
          <div className="parc-colonne">
            <div className="parc-squelette" style={{ height: 120 }} />
            <div className="parc-squelette" style={{ height: 220 }} />
          </div>
          <div className="parc-colonne">
            <div className="parc-squelette" style={{ height: 260 }} />
          </div>
        </div>
      </Page>
    );
  }

  const couleur = disponibiliteColor(parking.nbPlacesLibres, parking.nbPlaces);
  const complet = parking.nbPlacesLibres === 0;
  const niveaux = new Set(zones.map((z) => z.zone.niveau)).size;

  return (
    <Page>
      <FilAriane parking={parking} />

      <BandeauDemo style={{ marginBottom: 16 }} />

      <div className="parc-colonnes">
        {/* Colonne principale : le parking */}
        <div className="parc-colonne">
          <header className="parc-carte parc-entete">
            <span className="parc-pastille" aria-hidden="true">
              P
            </span>
            <div>
              <span className="parc-surtitre">Infos du parking</span>
              <h1>{parking.nom}</h1>
              <p>{parking.adresse}</p>
            </div>
            <span className="parc-dispo" style={{ color: complet ? theme.muted : theme.successText }}>
              <span style={{ background: couleur }} />
              {complet
                ? "Complet"
                : `${parking.nbPlacesLibres} place${pluriel(parking.nbPlacesLibres)} libre${pluriel(parking.nbPlacesLibres)}`}
            </span>
          </header>

          <section className="parc-carte">
            <h2>Disponibilité par niveau</h2>
            <ul className="parc-niveaux">
              {zones.map(({ zone, places }) => (
                <NiveauDisponibilite key={zone.id} zone={zone} hauteurMax={hauteurMinimale(places)} />
              ))}
            </ul>
          </section>

          <section className="parc-carte">
            <h2>Caractéristiques</h2>
            <ul className="parc-caracteristiques">
              <Caracteristique icone={<NiveauxIcon />}>
                {niveaux} niveau{niveaux > 1 ? "x" : ""} · {parking.nbPlaces} place{pluriel(parking.nbPlaces)}
              </Caracteristique>
              <Caracteristique icone={<HauteurIcon />}>
                {resume.hauteurMin != null ? `Hauteur maximale : ${metres(resume.hauteurMin)}` : "Sans limite de hauteur"}
              </Caracteristique>
              {resume.pmr > 0 && (
                <Caracteristique icone={<PmrIcon />}>
                  {resume.pmr} place{pluriel(resume.pmr)} PMR
                </Caracteristique>
              )}
              {resume.electrique > 0 && (
                <Caracteristique icone={<EclairIcon />}>
                  {resume.electrique} place{pluriel(resume.electrique)} avec recharge électrique
                </Caracteristique>
              )}
              <Caracteristique icone={<PlaceIcon />}>Place choisie sur le plan du parking</Caracteristique>
              <Caracteristique icone={<TelephoneIcon />}>Paiement et prolongation depuis l'application</Caracteristique>
              <Caracteristique icone={<ClocheIcon />}>Alerte {MINUTES_ALERTE} min avant la fin du stationnement</Caracteristique>
            </ul>
          </section>

          {resume.dimensions.length > 0 && (
            <section className="parc-carte">
              <h2>Dimensions des places</h2>
              <ul className="parc-dimensions">
                {resume.dimensions.map((dimension) => (
                  <li key={dimension.cle}>
                    <strong>
                      {metres(dimension.longueur)} × {metres(dimension.largeur)}
                    </strong>
                    <span>{dimension.libelle}</span>
                  </li>
                ))}
              </ul>
            </section>
          )}

          <section className="parc-carte">
            <h2>Bon à savoir</h2>
            <p className="parc-texte">
              L'entrée du parking se situe au {parking.adresse}. La place se choisit sur le plan, et le stationnement
              démarre dès que le paiement est validé.
            </p>
          </section>
        </div>

        {/* Colonne latérale : tarifs, situation, paiement */}
        <aside className="parc-colonne parc-colonne--laterale">
          <section className="parc-carte">
            <div className="parc-tarif">
              <strong>{formatEuros.format(parking.tarifHoraire)}</strong> / heure
            </div>
            <h2>Exemples de tarifs</h2>
            <table className="parc-tarifs">
              <thead>
                <tr>
                  <th scope="col">Durée</th>
                  <th scope="col">Tarif</th>
                </tr>
              </thead>
              <tbody>
                {DUREES_EXEMPLES_MIN.map((duree) => (
                  <tr key={duree}>
                    <td>{formatDuree(duree)}</td>
                    <td>{formatEuros.format((parking.tarifHoraire * duree) / 60)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <div className="parc-action">
              {complet ? (
                <p className="parc-complet">Ce parking est complet pour le moment.</p>
              ) : (
                <Link to={`/choisir-place?parkingId=${parkingId}`} className="parc-bouton">
                  Choisir une place
                </Link>
              )}
            </div>
          </section>

          <section className="parc-carte parc-situation">
            <MiniCarte parking={parking} />
            <div className="parc-liens">
              <Link to="/">
                <CarteIcon />
                Voir la carte en grand
              </Link>
              <a
                href={`https://www.google.com/maps/dir/?api=1&destination=${parking.latitude},${parking.longitude}`}
                target="_blank"
                rel="noreferrer"
              >
                <CibleIcon />
                M'y faire guider
              </a>
            </div>
          </section>

          <section className="parc-carte">
            <h2>Votre paiement en toute simplicité</h2>
            <ul className="parc-confiance">
              <li>
                <CocheIcon />
                Sans frais de réservation
              </li>
              <li>
                <CocheIcon />
                Prolongation à distance
              </li>
              <li>
                <CocheIcon />
                <span>
                  Paiement simulé
                  <small>Aucun débit réel</small>
                </span>
              </li>
            </ul>
          </section>
        </aside>
      </div>
    </Page>
  );
}

function Page({ children }) {
  return (
    <div className="parc-fond">
      <style>{STYLES_PARKING}</style>
      <div className="parc-page">{children}</div>
    </div>
  );
}

/** Fil d'Ariane : Parkings › nom du parking. */
function FilAriane({ parking }) {
  return (
    <nav aria-label="Fil d'Ariane" className="parc-ariane">
      <Link to="/">Parkings</Link>
      {parking && (
        <>
          <span aria-hidden="true">›</span>
          <span aria-current="page">{parking.nom}</span>
        </>
      )}
    </nav>
  );
}

/** Une zone du parking : niveau, places libres, taux de remplissage et hauteur maximale. */
function NiveauDisponibilite({ zone, hauteurMax }) {
  const pleinPct = zone.nbPlaces ? Math.round(((zone.nbPlaces - zone.nbPlacesLibres) / zone.nbPlaces) * 100) : 0;
  return (
    <li>
      <div className="parc-niveau-tete">
        <strong>
          Niveau {zone.niveau} · Zone {zone.code}
        </strong>
        <span>{pleinPct}% plein</span>
      </div>
      <div
        role="progressbar"
        aria-label={`Remplissage du niveau ${zone.niveau}, zone ${zone.code}`}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={pleinPct}
        className="parc-barre"
      >
        <div style={{ width: `${pleinPct}%`, background: disponibiliteColor(zone.nbPlacesLibres, zone.nbPlaces) }} />
      </div>
      <div className="parc-niveau-pied">
        <span>
          {zone.nbPlacesLibres} libre{pluriel(zone.nbPlacesLibres)} sur {zone.nbPlaces} place{pluriel(zone.nbPlaces)}
        </span>
        <span>{hauteurMax != null ? `Hauteur max ${metres(hauteurMax)}` : "Sans limite de hauteur"}</span>
      </div>
    </li>
  );
}

function Caracteristique({ icone, children }) {
  return (
    <li>
      {icone}
      <span>{children}</span>
    </li>
  );
}

/** Petite carte fixe, centrée sur le parking. */
function MiniCarte({ parking }) {
  const conteneurRef = useRef(null);

  useEffect(() => {
    const position = [parking.latitude, parking.longitude];
    const carte = L.map(conteneurRef.current, {
      zoomControl: false,
      dragging: false,
      scrollWheelZoom: false,
      doubleClickZoom: false,
      boxZoom: false,
      keyboard: false,
      touchZoom: false,
    }).setView(position, 16);
    carte.attributionControl.setPrefix('<a href="https://leafletjs.com" target="_blank" rel="noreferrer">Leaflet</a>');
    L.tileLayer(TUILES_URL, { attribution: TUILES_ATTRIBUTION, maxZoom: 19 }).addTo(carte);
    L.marker(position, { icon: ICONE_PARKING, interactive: false, keyboard: false }).addTo(carte);
    return () => carte.remove();
  }, [parking.latitude, parking.longitude]);

  return <div ref={conteneurRef} className="parc-carte-plan" role="img" aria-label={`Situation du ${parking.nom} sur la carte`} />;
}

const ICONE_PARKING = L.divIcon({
  className: "parc-repere",
  iconSize: [34, 42],
  iconAnchor: [17, 42],
  html: `<svg width="34" height="42" viewBox="0 0 34 42" aria-hidden="true">
    <path d="M17 41C17 41 32 26.5 32 16C32 7.7 25.3 1 17 1C8.7 1 2 7.7 2 16C2 26.5 17 41 17 41Z" fill="${theme.accent}" stroke="#FFFFFF" stroke-width="2"/>
    <text x="17" y="21" text-anchor="middle" font-size="14" font-weight="800" fill="#FFFFFF" font-family="Arial, sans-serif">P</text>
  </svg>`,
});

/** Hauteur maximale la plus basse parmi des places, ou null si aucune n'a de limite. */
function hauteurMinimale(places) {
  const hauteurs = places.map((p) => p.hauteurMax).filter((h) => h != null);
  return hauteurs.length > 0 ? Math.min(...hauteurs) : null;
}

/** Ce que les places du parking ont en commun : places PMR et électriques, hauteur maximale, dimensions par type. */
function resumerPlaces(places) {
  const dimensions = new Map();
  for (const place of places) {
    const cle = `${place.longueur}x${place.largeur}`;
    const groupe = dimensions.get(cle) ?? { cle, longueur: place.longueur, largeur: place.largeur, types: new Set() };
    groupe.types.add(place.type);
    dimensions.set(cle, groupe);
  }
  return {
    pmr: places.filter((p) => p.type === "PMR").length,
    electrique: places.filter((p) => p.type === "ELECTRIQUE").length,
    hauteurMin: hauteurMinimale(places),
    dimensions: [...dimensions.values()]
      .sort((a, b) => a.largeur - b.largeur)
      .map((d) => ({ ...d, libelle: [...d.types].map((type) => NOMS_TYPES[type] ?? type).join(", ") })),
  };
}

/** "30 min", "1 heure", "2 heures" */
function formatDuree(minutes) {
  if (minutes < 60) return `${minutes} min`;
  const heures = minutes / 60;
  return `${heures} heure${heures > 1 ? "s" : ""}`;
}

const ICONE = { width: 24, height: 24, viewBox: "0 0 24 24", fill: "none", stroke: "currentColor", strokeWidth: 1.6, strokeLinecap: "round", strokeLinejoin: "round", "aria-hidden": true };

function NiveauxIcon() {
  return (
    <svg {...ICONE}>
      <path d="M12 3 3 8l9 5 9-5-9-5Z" />
      <path d="m3 12 9 5 9-5" />
      <path d="m3 16 9 5 9-5" />
    </svg>
  );
}

function HauteurIcon() {
  return (
    <svg {...ICONE}>
      <path d="M5 4h14M5 20h14" />
      <path d="M12 7v10M9 9.5 12 7l3 2.5M9 14.5l3 2.5 3-2.5" />
    </svg>
  );
}

function PmrIcon() {
  return (
    <svg {...ICONE}>
      <circle cx="10" cy="4.5" r="1.4" />
      <path d="M10 8v6h5.5l2.5 5" />
      <path d="M10 10.5h4.5" />
      <path d="M7.5 11.5a5.5 5.5 0 1 0 7.2 7" />
    </svg>
  );
}

function EclairIcon() {
  return (
    <svg {...ICONE}>
      <path d="M13.5 2.5 5 13.5h5.5l-1 8L19 10h-6l.5-7.5Z" />
    </svg>
  );
}

function PlaceIcon() {
  return (
    <svg {...ICONE}>
      <rect x="4" y="4" width="16" height="16" rx="4" />
      <path d="M10 16V8h3a2.5 2.5 0 0 1 0 5h-3" />
    </svg>
  );
}

function TelephoneIcon() {
  return (
    <svg {...ICONE}>
      <rect x="7" y="3" width="10" height="18" rx="2.5" />
      <path d="M11 17.5h2" />
    </svg>
  );
}

function ClocheIcon() {
  return (
    <svg {...ICONE}>
      <path d="M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15L6 16Z" />
      <path d="M10 20.5a2 2 0 0 0 4 0" />
    </svg>
  );
}

function CarteIcon() {
  return (
    <svg {...ICONE} width={20} height={20}>
      <path d="m3 6 6-2 6 2 6-2v14l-6 2-6-2-6 2V6Z" />
      <path d="M9 4v14M15 6v14" />
    </svg>
  );
}

function CibleIcon() {
  return (
    <svg {...ICONE} width={20} height={20}>
      <circle cx="12" cy="12" r="7" />
      <circle cx="12" cy="12" r="2.5" />
      <path d="M12 2v3M12 19v3M2 12h3M19 12h3" />
    </svg>
  );
}

function CocheIcon() {
  return (
    <svg {...ICONE} width={20} height={20} strokeWidth={2}>
      <polyline points="5 12.5 10 17.5 19 7" />
    </svg>
  );
}

/** Les survols, le focus clavier et les tailles selon la largeur d'écran ne s'écrivent pas en styles en ligne. */
const STYLES_PARKING = `
  .parc-fond { min-height: 100dvh; background: ${theme.bg}; font-family: ${POLICE}; color: ${theme.ink}; }
  .parc-page { max-width: 1120px; margin: 0 auto; padding: 16px 16px 112px; box-sizing: border-box; }

  .parc-ariane { display: flex; align-items: center; gap: 8px; margin: 4px 0 16px; font-size: 13.5px; color: ${theme.muted}; min-width: 0; }
  .parc-ariane a { color: ${theme.accent}; font-weight: 600; text-decoration: none; }
  .parc-ariane a:hover { text-decoration: underline; }
  .parc-ariane span[aria-current] { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

  .parc-colonnes, .parc-colonne { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
  .parc-carte {
    padding: 20px; background: ${theme.surface}; border: 1px solid ${theme.border}; border-radius: 16px;
    box-shadow: 0 2px 8px rgba(18, 21, 28, 0.04);
  }
  .parc-carte h2 { margin: 0 0 16px; font-size: 16px; font-weight: 700; }

  /* En-tête : le parking */
  .parc-entete { display: flex; align-items: center; flex-wrap: wrap; gap: 14px 16px; }
  .parc-pastille {
    width: 64px; height: 64px; border-radius: 14px; flex-shrink: 0;
    display: flex; align-items: center; justify-content: center;
    background: ${theme.accent}; color: #FFFFFF; font-size: 30px; font-weight: 800;
  }
  .parc-entete > div { flex: 1; min-width: 180px; }
  .parc-surtitre { display: block; margin-bottom: 3px; font-size: 12px; font-weight: 700; letter-spacing: 0.06em; text-transform: uppercase; color: ${theme.accent}; }
  .parc-entete h1 { margin: 0; font-size: 20px; font-weight: 800; line-height: 1.25; }
  .parc-entete p { margin: 4px 0 0; font-size: 14px; color: ${theme.muted}; }
  .parc-dispo { display: flex; align-items: center; gap: 8px; font-size: 14px; font-weight: 700; white-space: nowrap; }
  .parc-dispo span { width: 10px; height: 10px; border-radius: 50%; }

  /* Disponibilité par niveau */
  .parc-niveaux { margin: 0; padding: 0; list-style: none; display: flex; flex-direction: column; gap: 18px; }
  .parc-niveau-tete, .parc-niveau-pied { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; }
  .parc-niveau-tete strong { font-size: 14.5px; }
  .parc-niveau-tete span, .parc-niveau-pied { font-size: 12.5px; color: ${theme.muted}; }
  .parc-barre { margin: 8px 0 6px; height: 6px; border-radius: 999px; background: #EEF1F4; overflow: hidden; }
  .parc-barre div { height: 100%; border-radius: 999px; }

  /* Caractéristiques */
  .parc-caracteristiques { margin: 0; padding: 0; list-style: none; display: grid; grid-template-columns: 1fr; gap: 14px 24px; }
  .parc-caracteristiques li { display: flex; align-items: center; gap: 12px; font-size: 14.5px; }
  /* Version sobre : listes à filets, sans icône décorative (les liens « carte » et « m'y guider » restent en texte). */
  .parc-caracteristiques li > svg, .parc-confiance li > svg, .parc-liens svg { display: none; }
  .parc-caracteristiques { gap: 0 24px; }
  .parc-caracteristiques li { padding: 10px 0; border-bottom: 1px solid ${theme.border}; }
  .parc-caracteristiques svg { flex-shrink: 0; color: ${theme.accent}; }

  .parc-dimensions { margin: 0; padding: 0; list-style: none; display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 10px; }
  .parc-dimensions li { padding: 12px 14px; border-radius: 12px; background: ${theme.stat}; }
  .parc-dimensions strong { display: block; font-size: 15px; }
  .parc-dimensions span { font-size: 12.5px; color: ${theme.muted}; }
  .parc-texte { margin: 0; font-size: 14.5px; line-height: 1.55; color: ${theme.muted}; }

  /* Tarifs et choix d'une place */
  .parc-tarif { margin-bottom: 18px; font-size: 14.5px; color: ${theme.muted}; }
  .parc-tarif strong { font-size: 26px; font-weight: 800; color: ${theme.ink}; }
  .parc-tarifs { width: 100%; border-collapse: collapse; font-size: 14.5px; }
  .parc-tarifs th { padding: 0 0 8px; font-size: 13px; font-weight: 700; text-align: left; color: ${theme.ink}; }
  .parc-tarifs td { padding: 9px 0; border-top: 1px solid ${theme.border}; }
  .parc-tarifs th:last-child, .parc-tarifs td:last-child { text-align: right; font-variant-numeric: tabular-nums; }
  .parc-bouton {
    display: block; text-align: center; padding: 16px; border-radius: 12px;
    background: ${theme.accent}; color: #FFFFFF; font-size: 15px; font-weight: 700; text-decoration: none;
    transition: filter 0.15s ease;
  }
  .parc-complet { margin: 0; padding: 14px; border-radius: 12px; background: ${theme.chip}; color: ${theme.muted}; font-size: 14px; text-align: center; }
  /* Téléphone / tablette : le bouton est fixé en bas de l'écran (au-dessus de la mini-carte). */
  .parc-action {
    position: fixed; left: 0; right: 0; bottom: 0; z-index: 1000;
    padding: 12px 16px calc(14px + env(safe-area-inset-bottom, 0px));
    background: ${theme.surface}; border-top: 1px solid ${theme.border}; box-shadow: 0 -8px 24px rgba(18, 21, 28, 0.08);
  }
  .parc-action > * { max-width: 608px; margin-left: auto; margin-right: auto; }

  /* Situation sur la carte */
  .parc-situation { padding: 0; overflow: hidden; }
  .parc-carte-plan { height: 220px; background: ${theme.map}; z-index: 0; }
  .parc-carte-plan .leaflet-tile-pane { filter: saturate(0.82) contrast(0.96) brightness(1.02); }
  .parc-carte-plan .leaflet-control-attribution { font-size: 10px; background: rgba(255, 255, 255, 0.85); color: ${theme.muted}; }
  .parc-carte-plan .leaflet-control-attribution a { color: ${theme.muted}; }
  .parc-repere { background: none; border: none; filter: drop-shadow(0 2px 3px rgba(18, 21, 28, 0.28)); }
  .parc-liens { display: flex; flex-wrap: wrap; justify-content: center; gap: 8px 24px; padding: 14px 16px; }
  .parc-liens a { display: flex; align-items: center; gap: 8px; min-height: 32px; color: ${theme.accent}; font-size: 14px; font-weight: 600; text-decoration: none; }
  .parc-liens a:hover { text-decoration: underline; }

  .parc-confiance { margin: 0; padding: 0; list-style: none; display: flex; flex-direction: column; gap: 12px; }
  .parc-confiance li { display: flex; align-items: center; gap: 12px; font-size: 14.5px; }
  .parc-confiance svg { flex-shrink: 0; color: ${theme.successText}; }
  .parc-confiance small { display: block; font-size: 12px; color: ${theme.muted}; }

  .parc-message { display: flex; flex-direction: column; gap: 8px; color: ${theme.danger}; font-size: 14px; }
  .parc-message a { color: ${theme.accent}; font-weight: 600; }
  .parc-squelette { border-radius: 16px; background: ${theme.chip}; animation: parc-squelette 1.2s ease-in-out infinite; }
  @keyframes parc-squelette { 50% { opacity: 0.45; } }

  .parc-bouton:focus-visible, .parc-ariane a:focus-visible, .parc-liens a:focus-visible, .parc-message a:focus-visible {
    outline: 3px solid ${theme.ink}; outline-offset: 2px; border-radius: 6px;
  }
  @media (hover: hover) {
    .parc-bouton:hover { filter: brightness(0.93); }
  }

  @media (min-width: 600px) {
    .parc-page { padding: 24px 24px 120px; }
    .parc-carte { padding: 24px; }
    .parc-situation { padding: 0; }
    .parc-caracteristiques { grid-template-columns: 1fr 1fr; }
  }

  /* Ordinateur : deux colonnes, le bouton reprend sa place dans la carte des tarifs. */
  @media (min-width: 900px) {
    .parc-page { padding: 28px 32px 48px; }
    .parc-colonnes { display: grid; grid-template-columns: minmax(0, 1fr) 400px; gap: 24px; align-items: start; }
    .parc-colonne { gap: 20px; }
    .parc-colonne--laterale { position: sticky; top: 24px; }
    .parc-entete h1 { font-size: 22px; }
    .parc-action { position: static; margin-top: 20px; padding: 0; background: none; border: none; box-shadow: none; }
    .parc-action > * { max-width: none; }
    .parc-carte-plan { height: 240px; }
  }
  @media (prefers-reduced-motion: reduce) {
    .parc-squelette { animation: none; }
  }
`;
