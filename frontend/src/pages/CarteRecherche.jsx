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
 *
 * Mise en page : téléphone / tablette = carte plein écran (maquette) ;
 * ordinateur (≥ 900 px) = liste des parkings à gauche, carte à droite.
 */
import React, { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { fetchParkings } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import useEstBureau from "../hooks/useEstBureau";
import { theme, disponibiliteColor } from "../theme";

const FILTRES_TYPE = [
  { type: "PMR", label: "PMR" },
  { type: "ELECTRIQUE", label: "Électrique" },
];

/** Au zoom 1, les parkings tiennent dans ce rayon (px) autour du centre de la carte. */
const RAYON_CADRAGE_MOBILE = 110;
const RAYON_CADRAGE_BUREAU = 220;
/** Échelle la plus fine au zoom 1 : évite de zoomer à l'extrême quand il n'y a qu'un parking. */
const METRES_PAR_PIXEL_MIN = 2;
/** Au-delà de cette distance des parkings, la position du conducteur n'entre pas dans le cadrage initial. */
const DISTANCE_CADRAGE_CONDUCTEUR_M = 3000;
/** Vitesse de marche moyenne, pour estimer le temps à pied jusqu'au parking. */
const VITESSE_MARCHE_M_PAR_MIN = 80;
/** Au-delà, on n'affiche que la distance : personne ne fait une heure de marche vers un parking. */
const TEMPS_MARCHE_MAX_MIN = 60;
const ZOOM_MIN = 0.25;
const ZOOM_MAX = 4;
const CLE_FAVORIS = "parkandsee.favoris";
const POLICE = "-apple-system, Segoe UI, Roboto, Arial, sans-serif";

export default function CarteRecherche() {
  const estBureau = useEstBureau();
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

  const recherchePanneau = (
    <PanneauRecherche
      recherche={recherche}
      onRecherche={setRecherche}
      afficherFiltres={afficherFiltres}
      onBasculerFiltres={() => setAfficherFiltres((v) => !v)}
      placesLibresSeulement={placesLibresSeulement}
      onPlacesLibres={() => setPlacesLibresSeulement((v) => !v)}
      typePlace={typePlace}
      onTypePlace={(type) => setTypePlace(typePlace === type ? null : type)}
      avecOmbre={!estBureau}
    />
  );

  const etat = loading ? (
    <EtatMessage>Recherche des parkings à proximité...</EtatMessage>
  ) : erreur ? (
    <EtatMessage isErreur>{erreur}</EtatMessage>
  ) : !selection ? (
    <EtatMessage>Aucun parking ne correspond à votre recherche.</EtatMessage>
  ) : null;

  const carte = (
    <Carte
      parkings={parkingsFiltres}
      tousLesParkings={parkings}
      selection={selection}
      position={position}
      centre={centre}
      zoom={zoom}
      onZoom={setZoom}
      onChoisir={choisirParking}
      onRecentrer={recentrer}
      rayonCadrage={estBureau ? RAYON_CADRAGE_BUREAU : RAYON_CADRAGE_MOBILE}
      centreY={estBureau ? "50%" : "44%"}
      basControles={estBureau ? 24 : 290}
    />
  );

  if (estBureau) {
    return (
      <div style={{ display: "flex", height: "100dvh", fontFamily: POLICE, background: theme.bg }}>
        <aside
          style={{
            width: 400,
            flexShrink: 0,
            display: "flex",
            flexDirection: "column",
            background: theme.surface,
            borderRight: `1px solid ${theme.border}`,
            boxShadow: "4px 0 16px rgba(18,21,28,0.04)",
            zIndex: 1,
          }}
        >
          <div style={{ padding: "24px 24px 16px" }}>
            <h1 style={{ fontSize: 22, fontWeight: 800, color: theme.ink, margin: "0 0 16px" }}>Trouver une place</h1>
            {recherchePanneau}
          </div>
          <div style={{ flex: 1, overflowY: "auto", padding: "0 24px 24px" }}>
            <div style={{ fontSize: 12.5, fontWeight: 700, color: theme.muted, margin: "4px 0 10px" }}>
              {parkingsFiltres.length} parking{parkingsFiltres.length > 1 ? "s" : ""}
            </div>
            {etat}
            <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
              {!loading &&
                !erreur &&
                parkingsFiltres.map((pk) => (
                  <FicheParking
                    key={pk.id}
                    parking={pk}
                    active={selection?.id === pk.id}
                    onSelection={() => choisirParking(pk)}
                    favori={favoris.includes(pk.id)}
                    onFavori={() => basculerFavori(pk.id)}
                  />
                ))}
            </div>
          </div>
        </aside>
        <main style={{ flex: 1, position: "relative" }}>{carte}</main>
      </div>
    );
  }

  return (
    <div style={{ position: "relative", height: "100dvh", fontFamily: POLICE }}>
      {carte}

      <div style={{ position: "absolute", top: 16, left: 16, right: 16, zIndex: 3, maxWidth: 560, margin: "0 auto" }}>
        {recherchePanneau}
      </div>

      {/* Fiche du parking sélectionné + liste */}
      <div style={{ position: "absolute", left: 16, right: 16, bottom: 16, zIndex: 3, maxWidth: 560, margin: "0 auto" }}>
        {etat ??
          (selection && (
            <FicheParking
              parking={selection}
              active
              favori={favoris.includes(selection.id)}
              onFavori={() => basculerFavori(selection.id)}
              flottante
            />
          ))}

        {parkingsFiltres.length > 0 && (
          <div
            role="list"
            aria-label="Parkings"
            style={{ display: "flex", gap: 8, marginTop: 12, overflowX: "auto", paddingBottom: 2 }}
          >
            {parkingsFiltres.map((pk) => (
              <PastilleParking
                key={pk.id}
                parking={pk}
                active={selection?.id === pk.id}
                onClick={() => choisirParking(pk)}
              />
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

function PanneauRecherche({
  recherche,
  onRecherche,
  afficherFiltres,
  onBasculerFiltres,
  placesLibresSeulement,
  onPlacesLibres,
  typePlace,
  onTypePlace,
  avecOmbre,
}) {
  return (
    <>
      <div
        style={{
          display: "flex",
          alignItems: "center",
          gap: 10,
          background: theme.surface,
          borderRadius: 14,
          padding: "10px 10px 10px 14px",
          border: avecOmbre ? "none" : `1px solid ${theme.borderStrong}`,
          boxShadow: avecOmbre ? "0 4px 14px rgba(18,21,28,0.10)" : "none",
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
          onChange={(e) => onRecherche(e.target.value)}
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
          onClick={onBasculerFiltres}
          aria-label={afficherFiltres ? "Masquer les filtres" : "Afficher les filtres"}
          aria-pressed={afficherFiltres}
          style={{ ...boutonIcone, width: 30, height: 30, borderRadius: 8, background: theme.chip, boxShadow: "none" }}
        >
          <FilterIcon />
        </button>
      </div>

      {afficherFiltres && (
        <div style={{ display: "flex", gap: 8, marginTop: 10, flexWrap: "wrap" }}>
          <Chip actif={placesLibresSeulement} onClick={onPlacesLibres} avecOmbre={avecOmbre}>
            Places libres
          </Chip>
          {FILTRES_TYPE.map((f) => (
            <Chip key={f.type} actif={typePlace === f.type} onClick={() => onTypePlace(f.type)} avecOmbre={avecOmbre}>
              {f.label}
            </Chip>
          ))}
        </div>
      )}

      <BandeauDemo style={{ marginTop: 10, boxShadow: avecOmbre ? "0 2px 8px rgba(18,21,28,0.10)" : "none" }} />
    </>
  );
}

/** Carte schématique : repères des parkings, position du conducteur, recentrage et zoom. */
function Carte({
  parkings,
  tousLesParkings,
  selection,
  position,
  centre,
  zoom,
  onZoom,
  onChoisir,
  onRecentrer,
  rayonCadrage,
  centreY,
  basControles,
}) {
  const centreParkings = moyenne(tousLesParkings);
  // La position du conducteur n'est cadrée que s'il est à proximité (une position IP / VPN peut être à des km).
  const conducteurProche =
    position && centreParkings && distanceMetres(position, centreParkings) <= DISTANCE_CADRAGE_CONDUCTEUR_M;
  const metresParPixel = cadrage(tousLesParkings, conducteurProche ? position : null, rayonCadrage);
  // Au chargement, la carte cadre tous les parkings ; elle se recentre ensuite sur le choix du conducteur.
  const origine = centre ?? centreParkings ?? position;
  const versEcran = (point) => projeter(point, origine, metresParPixel / zoom);

  return (
    <div
      style={{
        position: "absolute",
        inset: 0,
        overflow: "hidden",
        ...fondCarte(origine && versEcran(centreParkings ?? origine), zoom, centreY),
      }}
    >
      {origine &&
        parkings.map((pk) => {
          const { x, y } = versEcran(coords(pk));
          return (
            <Repere
              key={pk.id}
              parking={pk}
              actif={selection?.id === pk.id}
              x={x}
              y={y}
              centreY={centreY}
              onClick={() => onChoisir(pk)}
            />
          );
        })}

      {origine && position && <PointUtilisateur {...versEcran(position)} centreY={centreY} />}

      <div
        style={{
          position: "absolute",
          right: 16,
          bottom: basControles,
          zIndex: 2,
          display: "flex",
          flexDirection: "column",
          gap: 10,
        }}
      >
        <button onClick={onRecentrer} aria-label="Centrer sur ma position" style={boutonIcone}>
          <LocateIcon />
        </button>
        <div style={{ ...boutonIcone, flexDirection: "column", height: "auto", padding: 0 }}>
          <button onClick={() => onZoom((z) => Math.min(ZOOM_MAX, z * 1.5))} aria-label="Zoomer" style={boutonZoom}>
            +
          </button>
          <button onClick={() => onZoom((z) => Math.max(ZOOM_MIN, z / 1.5))} aria-label="Dézoomer" style={boutonZoom}>
            −
          </button>
        </div>
      </div>
    </div>
  );
}

function FicheParking({ parking, active, onSelection, favori, onFavori, flottante }) {
  const couleur = disponibiliteColor(parking.nbPlacesLibres, parking.nbPlaces);
  const ratioPct = parking.nbPlaces ? Math.round((parking.nbPlacesLibres / parking.nbPlaces) * 100) : 0;
  const tempsMarche = parking.distanceMetres != null ? formatTempsMarche(parking.distanceMetres) : null;

  return (
    <div
      onClick={onSelection}
      style={{
        background: theme.surface,
        borderRadius: 16,
        padding: 16,
        cursor: onSelection ? "pointer" : "default",
        border: flottante ? "none" : `${active ? 2 : 1}px solid ${active ? theme.accent : theme.border}`,
        boxShadow: flottante ? "0 8px 24px rgba(18,21,28,0.14)" : "none",
      }}
    >
      <div style={{ display: "flex", alignItems: "flex-start", justifyContent: "space-between", gap: 8 }}>
        <div style={{ minWidth: 0 }}>
          <div style={{ fontSize: 16, fontWeight: 700, color: theme.ink }}>{parking.nom}</div>
          <div style={{ fontSize: 12.5, color: theme.muted, marginTop: 3 }}>{parking.adresse}</div>
          {parking.distanceMetres != null && (
            <div style={{ display: "flex", alignItems: "center", gap: 5, fontSize: 12.5, color: theme.muted, marginTop: 6 }}>
              {tempsMarche && (
                <>
                  <WalkIcon />
                  <span style={{ color: theme.ink, fontWeight: 600 }}>{tempsMarche}</span>
                  <span aria-hidden="true">·</span>
                </>
              )}
              <span>{formatDistance(parking.distanceMetres)}</span>
            </div>
          )}
        </div>
        <button
          onClick={(e) => {
            e.stopPropagation();
            onFavori();
          }}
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

      {active && (
        <div style={{ display: "flex", gap: 10, marginTop: 16 }}>
          <Link
            to={`/plan-parking?parkingId=${parking.id}`}
            onClick={(e) => e.stopPropagation()}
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
            onClick={(e) => e.stopPropagation()}
            style={{ ...boutonAction, background: theme.accent, color: "#FFFFFF", border: `1px solid ${theme.accent}` }}
          >
            Choisir
          </Link>
        </div>
      )}
    </div>
  );
}

function PastilleParking({ parking, active, onClick }) {
  return (
    <button
      role="listitem"
      onClick={onClick}
      aria-current={active}
      style={{
        display: "flex",
        alignItems: "center",
        gap: 8,
        flexShrink: 0,
        cursor: "pointer",
        padding: "10px 14px",
        borderRadius: 999,
        border: "none",
        background: active ? theme.ink : theme.surface,
        color: active ? "#FFFFFF" : theme.ink,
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
          background: disponibiliteColor(parking.nbPlacesLibres, parking.nbPlaces),
        }}
      />
      {parking.nom}
    </button>
  );
}

function Repere({ parking, actif, x, y, centreY, onClick }) {
  const couleur = disponibiliteColor(parking.nbPlacesLibres, parking.nbPlaces);
  return (
    <button
      onClick={onClick}
      aria-label={`${parking.nom}, ${parking.nbPlacesLibres} places libres`}
      style={{
        position: "absolute",
        left: `calc(50% + ${x}px)`,
        top: `calc(${centreY} + ${y}px)`,
        transform: `translate(-50%, -100%) scale(${actif ? 1.15 : 1})`,
        transformOrigin: "bottom center",
        zIndex: actif ? 2 : 1,
        border: "none",
        background: "transparent",
        padding: 0,
        cursor: "pointer",
        filter: "drop-shadow(0 2px 3px rgba(18,21,28,0.25))",
      }}
    >
      <svg width="34" height="42" viewBox="0 0 34 42" aria-hidden="true" style={{ display: "block" }}>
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
      {/* Pastille du nombre de places : décalée au-dessus à droite du repère, avec un contour blanc pour ne pas se confondre avec lui. */}
      <span
        style={{
          position: "absolute",
          bottom: "100%",
          left: "100%",
          transform: "translate(-45%, 55%)",
          minWidth: 20,
          padding: "2px 6px",
          borderRadius: 999,
          border: "2px solid #FFFFFF",
          background: theme.ink,
          color: "#FFFFFF",
          fontSize: 11,
          fontWeight: 700,
          lineHeight: "14px",
          whiteSpace: "nowrap",
        }}
      >
        {parking.nbPlacesLibres}
      </span>
    </button>
  );
}

function PointUtilisateur({ x, y, centreY }) {
  return (
    <div
      aria-label="Votre position"
      style={{
        position: "absolute",
        left: `calc(50% + ${x}px)`,
        top: `calc(${centreY} + ${y}px)`,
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

function Chip({ actif, onClick, avecOmbre, children }) {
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
        border: avecOmbre || actif ? `1px solid ${actif ? theme.accent : theme.surface}` : `1px solid ${theme.borderStrong}`,
        boxShadow: avecOmbre ? "0 2px 8px rgba(18,21,28,0.10)" : "none",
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

function WalkIcon() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke={theme.ink} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="13" cy="4" r="1.6" fill={theme.ink} />
      <path d="M10 21l2-6-2.5-2.5 1-5 3.5 3.5 3 1" />
      <path d="M10.5 7.5L7 9.5v3" />
      <path d="M13 15.5l2 5.5" />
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

/**
 * Motif de fond de carte (720 × 600 px au zoom 1), répété à l'infini : petites rues, grands axes,
 * une avenue en diagonale et deux espaces verts. Purement décoratif : seuls les repères sont géolocalisés.
 */
const TUILE_CARTE = { largeur: 720, hauteur: 600 };
const SVG_TUILE_CARTE = `<svg xmlns="http://www.w3.org/2000/svg" width="720" height="600">
  <g fill="${theme.park}">
    <rect x="190" y="160" width="74" height="58" rx="10"/>
    <rect x="550" y="460" width="74" height="58" rx="10"/>
  </g>
  <g stroke="${theme.roadSmall}" stroke-width="4">
    <path d="M90 0V600M270 0V600M450 0V600M630 0V600M0 75H720M0 225H720M0 375H720M0 525H720"/>
  </g>
  <g stroke="${theme.road}" stroke-width="12">
    <path d="M180 0V600M540 0V600M0 150H720M0 450H720"/>
    <!-- Avenue en diagonale : les deux petits bouts complètent le trait aux coins, pour qu'il reste continu d'une tuile à l'autre -->
    <path d="M0 600L720 0M-40 33.3L40 -33.3M680 633.3L760 566.7" stroke-width="9"/>
  </g>
</svg>`;
const IMAGE_TUILE_CARTE = `url("data:image/svg+xml,${encodeURIComponent(SVG_TUILE_CARTE)}")`;

/** Fond de carte : le motif suit le déplacement (ancre) et le zoom de la carte. */
function fondCarte(ancre, zoom, centreY) {
  const x = ancre ? ancre.x : 0;
  const y = ancre ? ancre.y : 0;
  return {
    backgroundColor: theme.map,
    backgroundImage: IMAGE_TUILE_CARTE,
    backgroundSize: `${TUILE_CARTE.largeur * zoom}px ${TUILE_CARTE.hauteur * zoom}px`,
    backgroundPosition: `calc(50% + ${x}px) calc(${centreY} + ${y}px)`,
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

function distanceMetres(a, b) {
  const { x, y } = projeter(a, b, 1);
  return Math.hypot(x, y);
}

/** Échelle (mètres par pixel) qui fait tenir tous les parkings, et le conducteur s'il est fourni, dans le rayon donné. */
function cadrage(parkings, position, rayon) {
  const centre = moyenne(parkings);
  if (!centre) return 10;
  const points = parkings.map(coords).concat(position ? [position] : []);
  const distanceMax = Math.max(...points.map((p) => distanceMetres(p, centre)));
  return Math.max(distanceMax / rayon, METRES_PAR_PIXEL_MIN);
}

function formatDistance(metres) {
  return metres < 1000 ? `${metres} m` : `${(metres / 1000).toFixed(1).replace(".", ",")} km`;
}

/** Temps de marche estimé, ou null si le trajet est trop long pour être fait à pied. */
function formatTempsMarche(metres) {
  const minutes = Math.round(metres / VITESSE_MARCHE_M_PAR_MIN);
  if (minutes > TEMPS_MARCHE_MAX_MIN) return null;
  return minutes < 1 ? "< 1 min à pied" : `${minutes} min à pied`;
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
