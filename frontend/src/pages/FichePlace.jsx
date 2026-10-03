/**
 * Écran : Fiche place / parcours de sélection
 * User Story : US1 (parcours de sélection) – Localiser une place
 *              US3 (dimensions affichées) – Voir les dimensions de la place
 * Responsable : Mélissa Tefit (US1)
 *
 * Maquette : écran "4. Fiche place (US1 / US3)"
 *
 * Récupère le parking (GET /api/parkings/{id} : nom, tarif) et ses zones
 * (GET /api/parkings/{id}/zones), affiche les places de la zone choisie
 * (GET /api/zones/{id}/places) sur un plan, et permet de choisir une place
 * libre avant d'enchaîner vers le paiement (US2).
 *
 * Mise en page : téléphone / tablette = plan puis fiche de la place, bouton fixé en bas ;
 * ordinateur (≥ 900 px) = plan à gauche, fiche de la place et bouton à droite (reste visible au défilement).
 */
import React, { useEffect, useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { fetchParking, fetchPlaces, fetchZones } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import useEstBureau from "../hooks/useEstBureau";
import { theme } from "../theme";

const POLICE = "-apple-system, Segoe UI, Roboto, Arial, sans-serif";
/** Nombre de places par rangée quand les places n'ont pas de position sur le plan. */
const PLACES_PAR_RANGEE = 5;
/** Plan affiché pendant le chargement : deux rangées de cases grises. */
const RANGEES_SQUELETTE = 2;

export default function FichePlace() {
  const { parkingId } = useParams();
  const estBureau = useEstBureau();

  const [parking, setParking] = useState(null);
  const [zones, setZones] = useState([]);
  const [zoneId, setZoneId] = useState(null);
  const [places, setPlaces] = useState([]);
  const [placeId, setPlaceId] = useState(null);
  const [loading, setLoading] = useState(true);
  const [erreur, setErreur] = useState(null);

  // 1. Charger le parking et ses zones, sélectionner la première zone par défaut.
  useEffect(() => {
    let annule = false;
    setLoading(true);
    setErreur(null);

    Promise.all([fetchParking(parkingId), fetchZones(parkingId)])
      .then(([parkingData, zonesData]) => {
        if (annule) return;
        setParking(parkingData);
        setZones(zonesData);
        setZoneId(zonesData[0]?.id ?? null);
        if (zonesData.length === 0) setLoading(false);
      })
      .catch(() => {
        if (!annule) {
          setErreur("Impossible de charger ce parking.");
          setLoading(false);
        }
      });

    return () => {
      annule = true;
    };
  }, [parkingId]);

  // 2. Charger les places de la zone sélectionnée.
  useEffect(() => {
    if (!zoneId) return;
    let annule = false;
    setLoading(true);

    fetchPlaces(zoneId)
      .then((data) => {
        if (annule) return;
        setPlaces(data);
        setPlaceId(data.find((p) => p.statut === "LIBRE")?.id ?? null);
      })
      .catch(() => {
        if (!annule) setErreur("Impossible de charger les places de cette zone.");
      })
      .finally(() => {
        if (!annule) setLoading(false);
      });

    return () => {
      annule = true;
    };
  }, [zoneId]);

  const placeActive = useMemo(() => places.find((p) => p.id === placeId) ?? null, [places, placeId]);
  const zoneActive = useMemo(() => zones.find((z) => z.id === zoneId) ?? null, [zones, zoneId]);
  const nbLibres = places.filter((p) => p.statut === "LIBRE").length;
  const premierChargement = loading && places.length === 0;

  const boutonChoisir = placeActive && (
    <Link to={`/paiement?placeId=${placeActive.id}`} className="fiche-bouton-choisir">
      Choisir cette place
    </Link>
  );

  return (
    <div style={{ minHeight: "100dvh", background: theme.bg, fontFamily: POLICE }}>
      <style>{STYLES_FICHE}</style>
      <div className="fiche-page">
        <EnTete parking={parking} zone={zoneActive} />

        <BandeauDemo style={{ marginBottom: 12 }} />

        {erreur && <Message isErreur>{erreur}</Message>}
        {!erreur && !loading && zones.length === 0 && <Message>Ce parking n'a pas encore de zone.</Message>}

        {!erreur && (premierChargement || zones.length > 0) && (
          <>
            {zones.length > 1 && <SelecteurZone zones={zones} zoneId={zoneId} onChoisir={setZoneId} />}

            <div className="fiche-colonnes">
              {/* Plan de la zone */}
              <section className="fiche-carte" aria-busy={loading}>
                <div className="fiche-carte-titre">
                  <h2>Plan de la zone</h2>
                  {!premierChargement && (
                    <span style={{ color: nbLibres > 0 ? theme.successText : theme.muted }}>
                      {nbLibres} place{nbLibres > 1 ? "s" : ""} libre{nbLibres > 1 ? "s" : ""} sur {places.length}
                    </span>
                  )}
                </div>

                {premierChargement ? (
                  <PlanSquelette />
                ) : places.length === 0 ? (
                  <Message>Cette zone n'a pas encore de place.</Message>
                ) : (
                  <PlanZone
                    places={places}
                    placeId={placeId}
                    zone={zoneActive}
                    enChargement={loading}
                    onChoisir={setPlaceId}
                  />
                )}

                <Legende />
              </section>

              {/* Détail de la place choisie */}
              <aside className="fiche-detail">
                {premierChargement ? (
                  <DetailSquelette />
                ) : placeActive ? (
                  <DetailPlace place={placeActive} zone={zoneActive} tarifHoraire={parking?.tarifHoraire}>
                    {estBureau && boutonChoisir}
                  </DetailPlace>
                ) : (
                  !loading && <AucunePlaceLibre autresZones={zones.length > 1} />
                )}
              </aside>
            </div>
          </>
        )}
      </div>

      {/* Action principale, fixée en bas de l'écran (téléphone / tablette) */}
      {placeActive && !estBureau && (
        <div className="fiche-barre-action">
          <div className="fiche-barre-action-contenu">
            <div style={{ minWidth: 0 }}>
              <div style={{ fontSize: 15, fontWeight: 700, color: theme.ink }}>Place {placeActive.numero}</div>
              {parking?.tarifHoraire != null && (
                <div style={{ fontSize: 12.5, color: theme.muted, marginTop: 1 }}>{formatTarif(parking.tarifHoraire)} / h</div>
              )}
            </div>
            {boutonChoisir}
          </div>
        </div>
      )}
    </div>
  );
}

/** Retour à la carte, titre de l'écran et fil d'Ariane : parking › niveau › zone. */
function EnTete({ parking, zone }) {
  return (
    <header className="fiche-entete">
      <Link to="/" aria-label="Retour à la carte" className="fiche-retour">
        <BackIcon />
      </Link>
      <div style={{ minWidth: 0 }}>
        <h1>Choisir une place</h1>
        <nav aria-label="Fil d'Ariane" className="fiche-ariane">
          <span className="fiche-ariane-parking">{parking?.nom ?? "Chargement..."}</span>
          {zone && (
            <>
              <span aria-hidden="true">›</span>
              <span>Niveau {zone.niveau}</span>
              <span aria-hidden="true">›</span>
              <span style={{ color: theme.ink, fontWeight: 700 }}>Zone {zone.code}</span>
            </>
          )}
        </nav>
      </div>
    </header>
  );
}

function SelecteurZone({ zones, zoneId, onChoisir }) {
  return (
    <div className="fiche-zones" role="group" aria-label="Zones du parking">
      {zones.map((z) => {
        const actif = z.id === zoneId;
        return (
          <button key={z.id} onClick={() => onChoisir(z.id)} aria-pressed={actif} className="fiche-zone">
            Niveau {z.niveau} · Zone {z.code}
            <span className="fiche-zone-compteur">
              {z.nbPlacesLibres} libre{z.nbPlacesLibres > 1 ? "s" : ""}
            </span>
          </button>
        );
      })}
    </div>
  );
}

/**
 * Plan de la zone : les places gardent leur rangée et leur colonne réelles (positionX / positionY),
 * et les rangées sont séparées deux à deux par une allée de circulation, comme dans le parking.
 */
function PlanZone({ places, placeId, zone, enChargement, onChoisir }) {
  const { colonnes, rangees, cases } = useMemo(() => disposerPlaces(places), [places]);

  // Lignes de la grille : chaque rangée de places, avec une allée après une rangée sur deux.
  const lignes = [];
  for (let r = 0; r < rangees; r++) {
    lignes.push({ type: "rangee", rangee: r });
    if (r % 2 === 0) lignes.push({ type: "allee", cle: `allee-${r}` });
  }
  const ligneDeRangee = (r) => lignes.findIndex((l) => l.type === "rangee" && l.rangee === r) + 1;

  return (
    <div className="fiche-plan" style={{ opacity: enChargement ? 0.55 : 1 }}>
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
            onClick={() => onChoisir(place.id)}
            style={{ gridColumn: colonne + 1, gridRow: ligneDeRangee(rangee) }}
          />
        ))}
      </div>
    </div>
  );
}

function CasePlace({ place, active, onClick, style }) {
  const libre = place.statut === "LIBRE";
  const etat = !libre ? "occupee" : active ? "active" : "libre";
  const precision = place.type === "STANDARD" ? "" : `, ${formatType(place.type)}`;

  return (
    <button
      disabled={!libre}
      onClick={onClick}
      aria-pressed={libre ? active : undefined}
      aria-label={`Place ${place.numero}, ${libre ? (active ? "libre, sélectionnée" : "libre") : "occupée"}${precision}`}
      className={`fiche-place fiche-place--${etat}`}
      style={style}
    >
      <span className="fiche-place-icone" aria-hidden="true">
        {!libre ? <VoitureIcon /> : place.type === "PMR" ? <PmrIcon /> : place.type === "ELECTRIQUE" ? <EclairIcon /> : null}
      </span>
      <span className="fiche-place-numero">{place.numero}</span>
    </button>
  );
}

function Legende() {
  return (
    <ul className="fiche-legende" aria-label="Légende du plan">
      <li>
        <span className="fiche-legende-case fiche-place--libre" />
        Libre
      </li>
      <li>
        <span className="fiche-legende-case fiche-place--active" />
        Sélectionnée
      </li>
      <li>
        <span className="fiche-legende-case fiche-place--occupee" />
        Occupée
      </li>
      <li>
        <span className="fiche-legende-icone">
          <PmrIcon />
        </span>
        PMR
      </li>
      <li>
        <span className="fiche-legende-icone">
          <EclairIcon />
        </span>
        Électrique
      </li>
    </ul>
  );
}

function DetailPlace({ place, zone, tarifHoraire, children }) {
  return (
    // La clé relance la courte animation d'apparition à chaque changement de place.
    <div key={place.id} className="fiche-carte fiche-apparition" aria-live="polite">
      <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 12 }}>
        <div>
          <div style={{ fontSize: 12.5, fontWeight: 700, color: theme.muted }}>Place sélectionnée</div>
          <div style={{ fontSize: 26, fontWeight: 800, color: theme.ink, lineHeight: 1.15 }}>{place.numero}</div>
        </div>
        <span className="fiche-statut">
          <span />
          Libre
        </span>
      </div>

      <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
        <Badge>
          {place.type === "PMR" && <PmrIcon />}
          {place.type === "ELECTRIQUE" && <EclairIcon />}
          {formatType(place.type)}
        </Badge>
        {zone && (
          <Badge>
            Zone {zone.code} · Niveau {zone.niveau}
          </Badge>
        )}
      </div>

      <div style={{ display: "grid", gridTemplateColumns: "repeat(3, minmax(0, 1fr))", gap: 10 }}>
        <Stat label="Longueur" value={formatMetres(place.longueur)} />
        <Stat label="Largeur" value={formatMetres(place.largeur)} />
        <Stat label="Hauteur max" value={place.hauteurMax ? formatMetres(place.hauteurMax) : "—"} />
      </div>

      {tarifHoraire != null && (
        <div
          style={{
            display: "flex",
            justifyContent: "space-between",
            alignItems: "baseline",
            paddingTop: 14,
            borderTop: `1px solid ${theme.border}`,
          }}
        >
          <span style={{ fontSize: 13.5, color: theme.muted }}>Tarif</span>
          <span style={{ fontSize: 17, fontWeight: 800, color: theme.ink }}>
            {formatTarif(tarifHoraire)} <span style={{ fontSize: 13, fontWeight: 600, color: theme.muted }}>/ h</span>
          </span>
        </div>
      )}

      {children && (
        <div>
          {children}
          <div style={{ fontSize: 12, color: theme.muted, textAlign: "center", marginTop: 10 }}>
            Le paiement se fait à l'étape suivante.
          </div>
        </div>
      )}
    </div>
  );
}

function AucunePlaceLibre({ autresZones }) {
  return (
    <div className="fiche-carte" role="status" style={{ alignItems: "center", textAlign: "center", padding: "28px 20px" }}>
      <span className="fiche-vide-icone" aria-hidden="true">
        <VoitureIcon />
      </span>
      <div style={{ fontSize: 16, fontWeight: 700, color: theme.ink }}>Aucune place libre dans cette zone</div>
      <div style={{ fontSize: 13.5, color: theme.muted, lineHeight: 1.45 }}>
        {autresZones
          ? "Choisissez une autre zone ci-dessus, ou revenez à la carte pour un autre parking."
          : "Revenez à la carte pour choisir un autre parking."}
      </div>
      <Link to="/" className="fiche-bouton-secondaire">
        Retour à la carte
      </Link>
    </div>
  );
}

function PlanSquelette() {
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

function DetailSquelette() {
  return (
    <div className="fiche-carte" aria-hidden="true">
      <div className="fiche-squelette" style={{ height: 44, width: "45%", borderRadius: 10 }} />
      <div className="fiche-squelette" style={{ height: 26, width: "70%", borderRadius: 8 }} />
      <div className="fiche-squelette" style={{ height: 58, borderRadius: 10 }} />
      <div className="fiche-squelette" style={{ height: 24, borderRadius: 8 }} />
    </div>
  );
}

function Message({ children, isErreur }) {
  return (
    <div
      role={isErreur ? "alert" : "status"}
      style={{
        padding: 16,
        borderRadius: 12,
        background: isErreur ? "#FEF2F2" : theme.surface,
        border: `1px solid ${isErreur ? "#FECACA" : theme.border}`,
        color: isErreur ? theme.danger : theme.muted,
        fontSize: 13.5,
        textAlign: "center",
      }}
    >
      {children}
    </div>
  );
}

function Badge({ children }) {
  return (
    <div
      style={{
        display: "flex",
        alignItems: "center",
        gap: 5,
        padding: "6px 10px",
        borderRadius: 8,
        background: theme.chip,
        color: theme.muted,
        fontSize: 12.5,
        fontWeight: 700,
      }}
    >
      {children}
    </div>
  );
}

function Stat({ label, value }) {
  return (
    <div style={{ textAlign: "center", padding: "12px 4px", borderRadius: 10, background: theme.stat }}>
      <div style={{ fontSize: 16, fontWeight: 700, color: theme.ink }}>{value}</div>
      <div style={{ fontSize: 11.5, color: theme.muted, marginTop: 2 }}>{label}</div>
    </div>
  );
}

function BackIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke={theme.ink} strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <polyline points="15 18 9 12 15 6" />
    </svg>
  );
}

/** Les icônes des places prennent la couleur du texte de leur conteneur (currentColor). */
function PmrIcon() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="10" cy="4" r="1.8" fill="currentColor" stroke="none" />
      <path d="M10 8v6h5.5l2.5 5" />
      <path d="M10 10.5h4.5" />
      <path d="M7.5 11.5a5.5 5.5 0 1 0 7.2 7" />
    </svg>
  );
}

function EclairIcon() {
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
function disposerPlaces(places) {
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
const STYLES_FICHE = `
  .fiche-page { max-width: 640px; margin: 0 auto; padding: 16px 16px 112px; box-sizing: border-box; }
  .fiche-entete { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; }
  .fiche-entete h1 { margin: 0; font-size: 18px; font-weight: 800; color: ${theme.ink}; }
  .fiche-retour {
    width: 44px; height: 44px; border-radius: 12px; flex-shrink: 0;
    display: flex; align-items: center; justify-content: center;
    background: ${theme.surface}; border: 1px solid ${theme.border};
    transition: background 0.15s ease, border-color 0.15s ease;
  }
  .fiche-retour:hover { background: ${theme.chip}; border-color: ${theme.borderStrong}; }
  .fiche-ariane { display: flex; align-items: center; gap: 6px; margin-top: 2px; font-size: 12.5px; color: ${theme.muted}; white-space: nowrap; }
  /* Un nom de parking long est tronqué, le niveau et la zone restent toujours lisibles. */
  .fiche-ariane-parking { min-width: 0; overflow: hidden; text-overflow: ellipsis; }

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

  .fiche-colonnes { display: flex; flex-direction: column; gap: 14px; }
  .fiche-carte {
    display: flex; flex-direction: column; gap: 14px; padding: 16px;
    background: ${theme.surface}; border: 1px solid ${theme.border}; border-radius: 16px;
    box-shadow: 0 2px 8px rgba(18, 21, 28, 0.04);
  }
  .fiche-carte-titre { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; font-size: 12.5px; font-weight: 700; }
  .fiche-carte-titre h2 { margin: 0; font-size: 15px; font-weight: 700; color: ${theme.ink}; }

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
  .fiche-place--libre { background: ${theme.surface}; border-color: ${theme.placeLibreBorder}; color: ${theme.accent}; cursor: pointer; }
  .fiche-place--active {
    background: ${theme.accent}; border-color: ${theme.accent}; color: #FFFFFF; cursor: pointer;
    box-shadow: 0 6px 14px rgba(29, 111, 224, 0.35); transform: translateY(-2px);
  }
  .fiche-place--occupee { background: ${theme.chip}; border-color: ${theme.borderStrong}; color: ${theme.muted}; cursor: not-allowed; }
  .fiche-place--occupee .fiche-place-icone { height: 24px; color: ${theme.placeOccupee}; }
  .fiche-place--occupee .fiche-place-icone svg { height: 24px; width: auto; }
  .fiche-place--occupee .fiche-place-numero { font-size: 11px; }
  .fiche-place:focus-visible, .fiche-zone:focus-visible, .fiche-retour:focus-visible,
  .fiche-bouton-choisir:focus-visible, .fiche-bouton-secondaire:focus-visible {
    outline: 3px solid ${theme.ink}; outline-offset: 2px;
  }
  @media (hover: hover) {
    .fiche-place--libre:hover {
      border-color: ${theme.accent}; transform: translateY(-2px); box-shadow: 0 6px 14px rgba(18, 21, 28, 0.12);
    }
    .fiche-bouton-choisir:hover { filter: brightness(0.93); }
  }

  .fiche-legende {
    display: flex; flex-wrap: wrap; gap: 8px 16px; margin: 0; padding: 0; list-style: none;
    font-size: 12.5px; color: ${theme.muted};
  }
  .fiche-legende li { display: flex; align-items: center; gap: 6px; }
  .fiche-legende-case { width: 16px; height: 16px; box-sizing: border-box; border-radius: 5px; border-width: 2px; border-style: solid; box-shadow: none; transform: none; }
  .fiche-legende-icone { display: flex; color: ${theme.accent}; }

  .fiche-statut {
    display: flex; align-items: center; gap: 6px; padding: 6px 12px; border-radius: 999px;
    border: 1px solid ${theme.successBg}; color: ${theme.successText}; font-size: 12.5px; font-weight: 700;
  }
  .fiche-statut span { width: 8px; height: 8px; border-radius: 50%; background: ${theme.success}; }
  .fiche-vide-icone {
    width: 52px; height: 52px; border-radius: 50%; display: flex; align-items: center; justify-content: center;
    background: ${theme.chip}; color: ${theme.mutedLight};
  }

  .fiche-bouton-choisir {
    display: block; text-align: center; padding: 16px; border-radius: 12px;
    background: ${theme.accent}; color: #FFFFFF; font-size: 15px; font-weight: 700; text-decoration: none;
    transition: filter 0.15s ease;
  }
  .fiche-bouton-secondaire {
    padding: 12px 18px; border-radius: 11px; border: 1px solid ${theme.borderStrong};
    color: ${theme.ink}; font-size: 14px; font-weight: 700; text-decoration: none;
  }
  .fiche-barre-action {
    position: fixed; left: 0; right: 0; bottom: 0;
    padding: 12px 16px calc(14px + env(safe-area-inset-bottom, 0px));
    background: ${theme.surface}; border-top: 1px solid ${theme.border};
    box-shadow: 0 -8px 24px rgba(18, 21, 28, 0.08);
  }
  .fiche-barre-action-contenu { display: flex; align-items: center; gap: 16px; max-width: 608px; margin: 0 auto; }
  .fiche-barre-action-contenu .fiche-bouton-choisir { flex: 1; }

  .fiche-apparition { animation: fiche-apparition 0.18s ease-out; }
  @keyframes fiche-apparition { from { opacity: 0.4; transform: translateY(4px); } to { opacity: 1; transform: none; } }
  .fiche-squelette { border: none; background: ${theme.chip}; animation: fiche-squelette 1.2s ease-in-out infinite; }
  .fiche-plan .fiche-squelette { background: ${theme.surface}; }
  @keyframes fiche-squelette { 50% { opacity: 0.45; } }

  /* Tablette : mêmes blocs empilés, cases plus grandes. */
  @media (min-width: 600px) {
    .fiche-page { padding: 24px 24px 120px; }
    .fiche-entete h1 { font-size: 20px; }
    .fiche-carte { padding: 20px; }
    .fiche-plan { padding: 20px; }
    .fiche-grille { gap: 12px; }
    .fiche-place { height: 76px; font-size: 14px; }
    .fiche-allee { height: 36px; }
  }

  /* Ordinateur : plan à gauche, fiche de la place à droite. */
  @media (min-width: 900px) {
    .fiche-page { max-width: 1120px; padding: 32px 32px 48px; }
    .fiche-entete { margin-bottom: 24px; }
    .fiche-entete h1 { font-size: 22px; }
    .fiche-ariane { font-size: 13.5px; }
    .fiche-zones { margin-bottom: 16px; }
    .fiche-colonnes { display: grid; grid-template-columns: minmax(0, 1.6fr) minmax(320px, 1fr); gap: 24px; align-items: start; }
    .fiche-detail { position: sticky; top: 24px; }
    .fiche-carte { padding: 24px; gap: 18px; }
    .fiche-plan { padding: 28px 24px; }
    .fiche-grille { gap: 14px; }
    .fiche-place { height: 84px; font-size: 15px; }
    .fiche-allee { height: 44px; }
    .fiche-legende { gap: 10px 20px; font-size: 13px; }
  }

  @media (prefers-reduced-motion: reduce) {
    .fiche-place, .fiche-zone, .fiche-plan { transition: none; }
    .fiche-place--active, .fiche-place--libre:hover { transform: none; }
    .fiche-apparition, .fiche-squelette { animation: none; }
  }
`;

function formatType(type) {
  const noms = { STANDARD: "Standard", PMR: "PMR", ELECTRIQUE: "Électrique", MOTO: "Moto" };
  return noms[type] ?? type;
}

const formatDecimal = new Intl.NumberFormat("fr-FR", { minimumFractionDigits: 1, maximumFractionDigits: 2 });
const formatEuros = new Intl.NumberFormat("fr-FR", { style: "currency", currency: "EUR" });

function formatMetres(valeur) {
  return `${formatDecimal.format(valeur)} m`;
}

function formatTarif(valeur) {
  return formatEuros.format(valeur);
}
