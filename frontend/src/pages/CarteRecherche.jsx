/**
 * Écran : Carte + recherche de place
 * User Story : US1 – Localiser une place
 * Responsable : Mélissa Tefit
 *
 * Maquette : https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT → "3. Carte + recherche (US1)"
 *
 * Appelle GET /api/parkings (voir src/api.js) et place chaque parking sur une carte
 * schématique d'après sa latitude/longitude, avec le nombre de places libres.
 * Filtres : places libres, PMR / Électrique (l'API ne compte alors que ce type de place).
 * "Choisir" mène à la fiche place, "Voir la zone" au plan du parking (US6).
 */
import React, { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { fetchParkings } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import { theme, disponibiliteColor } from "../theme";

const FILTRES_TYPE = [
  { type: "PMR", label: "PMR" },
  { type: "ELECTRIQUE", label: "Électrique" },
];

/** Au zoom 1, les parkings tiennent dans ce rayon autour du centre (zone visible entre la recherche et la fiche). */
const RAYON_CADRAGE_PX = 110;
const ZOOM_MIN = 0.5;
const ZOOM_MAX = 4;
/** Hauteur (en % de l'écran) du centre de la carte : plus haut que le milieu, la fiche parking occupant le bas. */
const CENTRE_Y = "44%";
const CLE_FAVORIS = "parkandsee.favoris";

export default function CarteRecherche() {
  const [parkings, setParkings] = useState([]);
  const [loading, setLoading] = useState(true);
  const [erreur, setErreur] = useState(null);
  const [position, setPosition] = useState(null);
  const [recherche, setRecherche] = useState("");
  const [placesLibresSeulement, setPlacesLibresSeulement] = useState(true);
  const [typePlace, setTypePlace] = useState(null);
  const [afficherFiltres, setAfficherFiltres] = useState(true);
  const [selectionId, setSelectionId] = useState(null);
  const [centre, setCentre] = useState(null);
  const [zoom, setZoom] = useState(1);
  const [favoris, setFavoris] = useState(lireFavoris);

  // Position du conducteur : demandée une fois au chargement.
  useEffect(() => {
    obtenirPosition().then(setPosition);
  }, []);

  // Parkings : rechargés quand la position ou le type de place filtré change.
  useEffect(() => {
    let annule = false;
    setLoading(true);
    setErreur(null);
    fetchParkings({ ...(position ?? {}), type: typePlace })
      .then((data) => {
        if (!annule) setParkings(data);
      })
      .catch(() => {
        if (!annule) setErreur("Impossible de charger les parkings pour le moment.");
      })
      .finally(() => {
        if (!annule) setLoading(false);
      });
    return () => {
      annule = true;
    };
  }, [position, typePlace]);

  const parkingsFiltres = useMemo(() => {
    const terme = recherche.trim().toLowerCase();
    return parkings.filter((pk) => {
      const matchTexte =
        !terme || pk.nom.toLowerCase().includes(terme) || pk.adresse.toLowerCase().includes(terme);
      return matchTexte && (!placesLibresSeulement || pk.nbPlacesLibres > 0);
    });
  }, [parkings, recherche, placesLibresSeulement]);

  // La sélection suit les filtres : par défaut le premier parking (le plus proche si la position est connue).
  const selection = parkingsFiltres.find((pk) => pk.id === selectionId) ?? parkingsFiltres[0] ?? null;

  const metresParPixel = useMemo(() => cadrage(parkings, position), [parkings, position]);
  // Au chargement, la carte cadre tous les parkings ; elle se recentre ensuite sur le choix du conducteur.
  const origine = centre ?? moyenne(parkings) ?? position;

  function choisirParking(pk) {
    setSelectionId(pk.id);
    setCentre(coords(pk));
  }

  function recentrer() {
    obtenirPosition().then((pos) => {
      if (!pos) return;
      setPosition(pos);
      setCentre(pos);
    });
  }

  function basculerFavori(id) {
    const suivants = favoris.includes(id) ? favoris.filter((f) => f !== id) : [...favoris, id];
    setFavoris(suivants);
    ecrireFavoris(suivants);
  }

  const versEcran = (point) => projeter(point, origine, metresParPixel / zoom);

  return (
    <div
      style={{
        position: "relative",
        maxWidth: 480,
        height: "100dvh",
        margin: "0 auto",
        overflow: "hidden",
        fontFamily: "-apple-system, Segoe UI, Roboto, Arial, sans-serif",
        ...fondCarte(origine && versEcran(moyenne(parkings) ?? origine), zoom),
      }}
    >
      {/* Parkings */}
      {origine &&
        parkingsFiltres.map((pk) => {
          const { x, y } = versEcran(coords(pk));
          return (
            <Repere
              key={pk.id}
              parking={pk}
              actif={selection?.id === pk.id}
              x={x}
              y={y}
              onClick={() => choisirParking(pk)}
            />
          );
        })}

      {/* Position du conducteur */}
      {origine && position && <PointUtilisateur {...versEcran(position)} />}

      {/* Recherche + filtres */}
      <div style={{ position: "absolute", top: 16, left: 16, right: 16, zIndex: 3 }}>
        <div
          style={{
            display: "flex",
            alignItems: "center",
            gap: 10,
            background: theme.surface,
            borderRadius: 14,
            padding: "10px 10px 10px 14px",
            boxShadow: "0 4px 14px rgba(18,21,28,0.10)",
          }}
        >
          <SearchIcon />
          <label htmlFor="recherche-adresse" style={visuallyHidden}>
            Adresse, zone ou parking
          </label>
          <input
            id="recherche-adresse"
            type="text"
            placeholder="Adresse, zone, parking..."
            value={recherche}
            onChange={(e) => setRecherche(e.target.value)}
            style={{
              flexGrow: 1,
              minWidth: 0,
              border: "none",
              outline: "none",
              fontSize: 15,
              color: theme.ink,
              background: "transparent",
            }}
          />
          <button
            onClick={() => setAfficherFiltres((v) => !v)}
            aria-label={afficherFiltres ? "Masquer les filtres" : "Afficher les filtres"}
            aria-pressed={afficherFiltres}
            style={{ ...boutonIcone, width: 30, height: 30, borderRadius: 8, background: theme.chip, boxShadow: "none" }}
          >
            <FilterIcon />
          </button>
        </div>

        {afficherFiltres && (
          <div style={{ display: "flex", gap: 8, marginTop: 10, flexWrap: "wrap" }}>
            <Chip actif={placesLibresSeulement} onClick={() => setPlacesLibresSeulement((v) => !v)}>
              Places libres
            </Chip>
            {FILTRES_TYPE.map((f) => (
              <Chip
                key={f.type}
                actif={typePlace === f.type}
                onClick={() => setTypePlace(typePlace === f.type ? null : f.type)}
              >
                {f.label}
              </Chip>
            ))}
          </div>
        )}

        <BandeauDemo style={{ marginTop: 10, boxShadow: "0 2px 8px rgba(18,21,28,0.10)" }} />
      </div>

      {/* Recentrer + zoom */}
      <div
        style={{
          position: "absolute",
          right: 16,
          bottom: 290,
          zIndex: 2,
          display: "flex",
          flexDirection: "column",
          gap: 10,
        }}
      >
        <button onClick={recentrer} aria-label="Centrer sur ma position" style={boutonIcone}>
          <LocateIcon />
        </button>
        <div style={{ ...boutonIcone, flexDirection: "column", height: "auto", padding: 0 }}>
          <button
            onClick={() => setZoom((z) => Math.min(ZOOM_MAX, z * 1.5))}
            aria-label="Zoomer"
            style={boutonZoom}
          >
            +
          </button>
          <button
            onClick={() => setZoom((z) => Math.max(ZOOM_MIN, z / 1.5))}
            aria-label="Dézoomer"
            style={boutonZoom}
          >
            −
          </button>
        </div>
      </div>

      {/* Fiche du parking sélectionné + liste */}
      <div style={{ position: "absolute", left: 16, right: 16, bottom: 16, zIndex: 3 }}>
        {loading && <EtatMessage>Recherche des parkings à proximité...</EtatMessage>}
        {!loading && erreur && <EtatMessage isErreur>{erreur}</EtatMessage>}
        {!loading && !erreur && !selection && (
          <EtatMessage>Aucun parking ne correspond à votre recherche.</EtatMessage>
        )}
        {!loading && !erreur && selection && (
          <FicheParking
            parking={selection}
            favori={favoris.includes(selection.id)}
            onFavori={() => basculerFavori(selection.id)}
          />
        )}

        {parkingsFiltres.length > 0 && (
          <div
            role="list"
            aria-label="Parkings"
            style={{ display: "flex", gap: 8, marginTop: 12, overflowX: "auto", paddingBottom: 2 }}
          >
            {parkingsFiltres.map((pk) => {
              const actif = selection?.id === pk.id;
              return (
                <button
                  key={pk.id}
                  role="listitem"
                  onClick={() => choisirParking(pk)}
                  aria-current={actif}
                  style={{
                    display: "flex",
                    alignItems: "center",
                    gap: 8,
                    flexShrink: 0,
                    cursor: "pointer",
                    padding: "10px 14px",
                    borderRadius: 999,
                    border: "none",
                    background: actif ? theme.ink : theme.surface,
                    color: actif ? "#FFFFFF" : theme.ink,
                    fontSize: 13,
                    fontWeight: 700,
                    boxShadow: "0 2px 8px rgba(18,21,28,0.10)",
                  }}
                >
                  <span
                    style={{
                      width: 8,
                      height: 8,
                      borderRadius: "50%",
                      background: disponibiliteColor(pk.nbPlacesLibres, pk.nbPlaces),
                    }}
                  />
                  {pk.nom}
                </button>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}

function FicheParking({ parking, favori, onFavori }) {
  const couleur = disponibiliteColor(parking.nbPlacesLibres, parking.nbPlaces);
  const ratioPct = parking.nbPlaces ? Math.round((parking.nbPlacesLibres / parking.nbPlaces) * 100) : 0;

  return (
    <div
      style={{
        background: theme.surface,
        borderRadius: 16,
        padding: 16,
        boxShadow: "0 8px 24px rgba(18,21,28,0.14)",
      }}
    >
      <div style={{ display: "flex", alignItems: "flex-start", justifyContent: "space-between", gap: 8 }}>
        <div style={{ minWidth: 0 }}>
          <div style={{ fontSize: 16, fontWeight: 700, color: theme.ink }}>{parking.nom}</div>
          <div style={{ fontSize: 12.5, color: theme.muted, marginTop: 3 }}>
            {parking.adresse}
            {parking.distanceMetres != null ? ` · ${formatDistance(parking.distanceMetres)}` : ""}
          </div>
        </div>
        <button
          onClick={onFavori}
          aria-label={favori ? "Retirer des favoris" : "Ajouter aux favoris"}
          aria-pressed={favori}
          style={{ border: "none", background: "transparent", cursor: "pointer", padding: 2, flexShrink: 0 }}
        >
          <StarIcon rempli={favori} />
        </button>
      </div>

      <div style={{ display: "flex", justifyContent: "space-between", marginTop: 14, fontSize: 12.5 }}>
        <span style={{ color: theme.muted }}>Disponibilité</span>
        <span style={{ color: couleur, fontWeight: 700 }}>
          {parking.nbPlacesLibres} / {parking.nbPlaces} libres
        </span>
      </div>
      <div style={{ marginTop: 8, height: 6, borderRadius: 999, background: "#EEF1F4", overflow: "hidden" }}>
        <div style={{ height: "100%", width: `${ratioPct}%`, background: couleur, borderRadius: 999 }} />
      </div>

      <div style={{ display: "flex", gap: 10, marginTop: 16 }}>
        <Link
          to={`/plan-parking?parkingId=${parking.id}`}
          style={{
            ...boutonAction,
            background: theme.surface,
            color: theme.ink,
            border: `1px solid ${theme.borderStrong}`,
          }}
        >
          Voir la zone
        </Link>
        <Link
          to={`/fiche-place/${parking.id}`}
          style={{ ...boutonAction, background: theme.accent, color: "#FFFFFF", border: `1px solid ${theme.accent}` }}
        >
          Choisir
        </Link>
      </div>
    </div>
  );
}

function Repere({ parking, actif, x, y, onClick }) {
  const couleur = disponibiliteColor(parking.nbPlacesLibres, parking.nbPlaces);
  return (
    <button
      onClick={onClick}
      aria-label={`${parking.nom}, ${parking.nbPlacesLibres} places libres`}
      style={{
        position: "absolute",
        left: `calc(50% + ${x}px)`,
        top: `calc(${CENTRE_Y} + ${y}px)`,
        transform: `translate(-50%, -100%) scale(${actif ? 1.15 : 1})`,
        transformOrigin: "bottom center",
        zIndex: actif ? 2 : 1,
        border: "none",
        background: "transparent",
        padding: 0,
        cursor: "pointer",
      }}
    >
      <svg width="34" height="42" viewBox="0 0 34 42" aria-hidden="true">
        <path
          d="M17 41C17 41 32 26.5 32 16C32 7.7 25.3 1 17 1C8.7 1 2 7.7 2 16C2 26.5 17 41 17 41Z"
          fill={couleur}
          stroke="#FFFFFF"
          strokeWidth="2"
        />
        <text x="17" y="21" textAnchor="middle" fontSize="14" fontWeight="800" fill="#FFFFFF" fontFamily="Arial, sans-serif">
          P
        </text>
      </svg>
      <span
        style={{
          position: "absolute",
          top: -8,
          left: 20,
          minWidth: 18,
          padding: "2px 6px",
          borderRadius: 999,
          background: theme.ink,
          color: "#FFFFFF",
          fontSize: 11,
          fontWeight: 700,
          lineHeight: "14px",
        }}
      >
        {parking.nbPlacesLibres}
      </span>
    </button>
  );
}

function PointUtilisateur({ x, y }) {
  return (
    <div
      aria-label="Votre position"
      style={{
        position: "absolute",
        left: `calc(50% + ${x}px)`,
        top: `calc(${CENTRE_Y} + ${y}px)`,
        transform: "translate(-50%, -50%)",
        width: 32,
        height: 32,
        borderRadius: "50%",
        background: "rgba(29,111,224,0.18)",
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
      }}
    >
      <div
        style={{
          width: 14,
          height: 14,
          borderRadius: "50%",
          background: theme.accent,
          border: "3px solid #FFFFFF",
          boxShadow: "0 1px 4px rgba(18,21,28,0.25)",
        }}
      />
    </div>
  );
}

function Chip({ actif, onClick, children }) {
  return (
    <button
      onClick={onClick}
      aria-pressed={actif}
      style={{
        cursor: "pointer",
        padding: "8px 16px",
        borderRadius: 999,
        fontSize: 13,
        fontWeight: 700,
        background: actif ? theme.accent : theme.surface,
        color: actif ? "#FFFFFF" : theme.ink,
        border: "none",
        boxShadow: "0 2px 8px rgba(18,21,28,0.10)",
      }}
    >
      {children}
    </button>
  );
}

function EtatMessage({ children, isErreur }) {
  return (
    <div
      style={{
        padding: 16,
        borderRadius: 16,
        background: isErreur ? "#FEF2F2" : theme.surface,
        color: isErreur ? theme.danger : theme.muted,
        fontSize: 13.5,
        textAlign: "center",
        boxShadow: "0 8px 24px rgba(18,21,28,0.14)",
      }}
    >
      {children}
    </div>
  );
}

function SearchIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke={theme.muted} strokeWidth="2" strokeLinecap="round" aria-hidden="true">
      <circle cx="11" cy="11" r="7" />
      <line x1="21" y1="21" x2="16.65" y2="16.65" />
    </svg>
  );
}

function FilterIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke={theme.ink} strokeWidth="2" strokeLinecap="round" aria-hidden="true">
      <line x1="4" y1="7" x2="20" y2="7" />
      <line x1="7" y1="12" x2="17" y2="12" />
      <line x1="10" y1="17" x2="14" y2="17" />
    </svg>
  );
}

function LocateIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke={theme.ink} strokeWidth="2" strokeLinecap="round" aria-hidden="true">
      <circle cx="12" cy="12" r="4" />
      <line x1="12" y1="2" x2="12" y2="6" />
      <line x1="12" y1="18" x2="12" y2="22" />
      <line x1="2" y1="12" x2="6" y2="12" />
      <line x1="18" y1="12" x2="22" y2="12" />
    </svg>
  );
}

function StarIcon({ rempli }) {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" aria-hidden="true"
      fill={rempli ? theme.star : "none"} stroke={rempli ? "#8A6400" : theme.mutedLight} strokeWidth="1.6" strokeLinejoin="round">
      <polygon points="12 2.5 14.9 8.6 21.5 9.4 16.6 13.9 17.9 20.5 12 17.2 6.1 20.5 7.4 13.9 2.5 9.4 9.1 8.6" />
    </svg>
  );
}

const visuallyHidden = {
  position: "absolute",
  width: 1,
  height: 1,
  overflow: "hidden",
  clip: "rect(0 0 0 0)",
};

const boutonIcone = {
  width: 40,
  height: 40,
  borderRadius: 10,
  border: "none",
  background: theme.surface,
  boxShadow: "0 2px 8px rgba(18,21,28,0.12)",
  display: "flex",
  alignItems: "center",
  justifyContent: "center",
  cursor: "pointer",
  flexShrink: 0,
};

const boutonZoom = {
  width: 40,
  height: 40,
  border: "none",
  background: "transparent",
  fontSize: 20,
  fontWeight: 600,
  color: theme.ink,
  cursor: "pointer",
};

const boutonAction = {
  flex: 1,
  textAlign: "center",
  padding: 13,
  borderRadius: 11,
  fontSize: 14,
  fontWeight: 700,
  textDecoration: "none",
};

/** Fond de carte schématique : rues blanches qui suivent le déplacement et le zoom. */
function fondCarte(ancre, zoom) {
  const pasX = 240 * zoom;
  const pasY = 210 * zoom;
  const rue = 22;
  const x = ancre ? ancre.x : 0;
  const y = ancre ? ancre.y : 0;
  return {
    backgroundColor: theme.map,
    backgroundImage: [
      `linear-gradient(90deg, transparent ${pasX / 2 - rue / 2}px, ${theme.road} ${pasX / 2 - rue / 2}px, ${theme.road} ${pasX / 2 + rue / 2}px, transparent ${pasX / 2 + rue / 2}px)`,
      `linear-gradient(0deg, transparent ${pasY / 2 - rue / 2}px, ${theme.road} ${pasY / 2 - rue / 2}px, ${theme.road} ${pasY / 2 + rue / 2}px, transparent ${pasY / 2 + rue / 2}px)`,
    ].join(", "),
    backgroundSize: `${pasX}px ${pasY}px`,
    backgroundPosition: `calc(50% + ${x}px) calc(${CENTRE_Y} + ${y}px)`,
  };
}

function coords(pk) {
  return { lat: pk.latitude, lon: pk.longitude };
}

function moyenne(parkings) {
  if (parkings.length === 0) return null;
  return {
    lat: parkings.reduce((s, pk) => s + pk.latitude, 0) / parkings.length,
    lon: parkings.reduce((s, pk) => s + pk.longitude, 0) / parkings.length,
  };
}

/** Décalage en pixels d'un point par rapport à l'origine (projection équirectangulaire, suffisante à l'échelle d'une ville). */
function projeter(point, origine, metresParPixel) {
  const dxMetres = (point.lon - origine.lon) * 111_320 * Math.cos((origine.lat * Math.PI) / 180);
  const dyMetres = (origine.lat - point.lat) * 110_540;
  return { x: dxMetres / metresParPixel, y: dyMetres / metresParPixel };
}

/** Échelle qui fait tenir tous les parkings (et le conducteur) autour du centre. */
function cadrage(parkings, position) {
  const centre = moyenne(parkings);
  if (!centre) return 10;
  const points = parkings.map(coords).concat(position ? [position] : []);
  const distanceMax = Math.max(
    ...points.map((p) => {
      const { x, y } = projeter(p, centre, 1);
      return Math.hypot(x, y);
    })
  );
  return Math.max(distanceMax / RAYON_CADRAGE_PX, 1);
}

function formatDistance(metres) {
  return metres < 1000 ? `${metres} m` : `${(metres / 1000).toFixed(1).replace(".", ",")} km`;
}

function lireFavoris() {
  try {
    return JSON.parse(localStorage.getItem(CLE_FAVORIS)) ?? [];
  } catch {
    return [];
  }
}

function ecrireFavoris(favoris) {
  try {
    localStorage.setItem(CLE_FAVORIS, JSON.stringify(favoris));
  } catch {
    // Stockage indisponible (navigation privée...) : les favoris restent le temps de la session.
  }
}

/** Position du conducteur, si l'utilisateur autorise la géolocalisation ; sinon null. */
function obtenirPosition() {
  return new Promise((resolve) => {
    if (!navigator.geolocation) {
      resolve(null);
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => resolve({ lat: pos.coords.latitude, lon: pos.coords.longitude }),
      () => resolve(null),
      { timeout: 2000 }
    );
  });
}
