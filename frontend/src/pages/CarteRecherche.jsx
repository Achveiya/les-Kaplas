/**
 * Écran : Carte + recherche de place
 * User Story : US1 – Localiser une place
 * Responsable : Mélissa Tefit
 *
 * Maquette : écran "3. Carte + recherche (US1)"
 *
 * Appelle GET /api/parkings (voir src/api.js) et place chaque parking sur une vraie carte
 * (Leaflet, fond OpenStreetMap) d'après sa latitude/longitude, avec le nombre de places libres.
 * Filtres : places libres, PMR / Électrique (l'API ne compte alors que ce type de place).
 * "Choisir" mène au plan du parking (ChoisirPlace.jsx, US6), où le conducteur choisit sa place ; "Infos parking" mène aux
 * infos du parking (InfosParking.jsx).
 *
 * Mise en page : téléphone / tablette = carte plein écran (maquette) ;
 * ordinateur (≥ 900 px) = liste des parkings à gauche, carte à droite.
 */
import React, { useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { fetchParkings } from "../api";
import SelecteurGabarit from "../components/SelecteurGabarit";
import BandeauDemo from "../components/BandeauDemo";
import { BoutonCompte } from "../components/Compte";
import Marque from "../components/Marque";
import useEstBureau from "../hooks/useEstBureau";
import { theme, disponibiliteColor } from "../theme";

const FILTRES_TYPE = [
  { type: "PMR", label: "PMR" },
  { type: "ELECTRIQUE", label: "Électrique" },
];

/** Fond de carte : tuiles OpenStreetMap (gratuites, sans clé d'API). */
const TUILES_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
/** Mention légale exigée par OpenStreetMap : elle doit rester visible sur la carte. */
const TUILES_ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">OpenStreetMap</a> contributors';
/** Vue affichée tant que les parkings ne sont pas chargés : la France entière. */
const VUE_INITIALE = { centre: [46.6, 2.4], zoom: 6 };
/** Zoom le plus serré du cadrage automatique : évite de zoomer à l'extrême quand il n'y a qu'un parking. */
const ZOOM_MAX_CADRAGE = 17;
/** Zoom minimal quand la carte se centre sur un parking ou sur le conducteur. */
const ZOOM_MIN_CENTRAGE = 15;
/** Au-delà de cette distance des parkings, la position du conducteur n'entre pas dans le cadrage. */
const DISTANCE_CADRAGE_CONDUCTEUR_M = 3000;
/** Espace (px) à laisser libre autour des repères : sur téléphone, la recherche et la fiche recouvrent la carte. */
const MARGES_CARTE_MOBILE = { haut: 240, bas: 300, cotes: 48 };
const MARGES_CARTE_BUREAU = { haut: 72, bas: 48, cotes: 64 };
/** Vitesse de marche moyenne, pour estimer le temps à pied jusqu'au parking. */
const VITESSE_MARCHE_M_PAR_MIN = 80;
/** Au-delà, on n'affiche que la distance : personne ne fait une heure de marche vers un parking. */
const TEMPS_MARCHE_MAX_MIN = 60;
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
      selection={selection}
      position={position}
      centre={centre}
      onChoisir={choisirParking}
      onRecentrer={recentrer}
      marges={estBureau ? MARGES_CARTE_BUREAU : MARGES_CARTE_MOBILE}
      basControles={estBureau ? 24 : 290}
      basAttribution={estBureau ? 0 : 282}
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
            <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 12, marginBottom: 22 }}>
              <Marque />
              <BoutonCompte />
            </div>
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

      <div style={{ position: "absolute", top: 12, left: 16, right: 16, zIndex: 3, maxWidth: 560, margin: "0 auto" }}>
        <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 12, marginBottom: 8 }}>
          <Marque compacte />
          <BoutonCompte ombre />
        </div>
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

      <SelecteurGabarit style={{ marginTop: 10, boxShadow: avecOmbre ? "0 2px 8px rgba(18,21,28,0.10)" : "none", border: avecOmbre ? "none" : undefined }} />
      <BandeauDemo style={{ marginTop: 10, boxShadow: avecOmbre ? "0 2px 8px rgba(18,21,28,0.10)" : "none" }} />
    </>
  );
}

/** Carte Leaflet (fond OpenStreetMap) : repères des parkings, position du conducteur, recentrage et zoom. */
function Carte({ parkings, selection, position, centre, onChoisir, onRecentrer, marges, basControles, basAttribution }) {
  const conteneurRef = useRef(null);
  const carteRef = useRef(null);
  const reperesRef = useRef(new Map());
  const pointConducteurRef = useRef(null);
  const dejaCadreeRef = useRef(false);
  const [fondIndisponible, setFondIndisponible] = useState(false);
  // Les écouteurs Leaflet sont posés une seule fois : ils lisent toujours la dernière version de ces valeurs.
  const onChoisirRef = useRef(onChoisir);
  onChoisirRef.current = onChoisir;
  const margesRef = useRef(marges);
  margesRef.current = marges;

  // Création de la carte, une seule fois ; elle est détruite quand l'écran est quitté.
  useEffect(() => {
    const carte = L.map(conteneurRef.current, { zoomControl: false, attributionControl: false, minZoom: 3 }).setView(
      VUE_INITIALE.centre,
      VUE_INITIALE.zoom
    );
    L.control
      .attribution({ position: "bottomleft", prefix: '<a href="https://leafletjs.com" target="_blank" rel="noreferrer">Leaflet</a>' })
      .addTo(carte);
    const tuiles = L.tileLayer(TUILES_URL, { attribution: TUILES_ATTRIBUTION, maxZoom: 19 }).addTo(carte);
    tuiles.on("tileerror", () => setFondIndisponible(true));
    tuiles.on("tileload", () => setFondIndisponible(false));
    carteRef.current = carte;
    return () => {
      carte.remove();
      carteRef.current = null;
      reperesRef.current = new Map();
      pointConducteurRef.current = null;
      dejaCadreeRef.current = false;
    };
  }, []);

  // Repères : un par parking affiché, mis à jour quand la disponibilité ou la sélection change.
  useEffect(() => {
    const reperes = reperesRef.current;
    const idsAffiches = new Set(parkings.map((pk) => pk.id));
    for (const [id, repere] of reperes) {
      if (!idsAffiches.has(id)) {
        repere.remove();
        reperes.delete(id);
      }
    }
    for (const pk of parkings) {
      const actif = selection?.id === pk.id;
      const apparence = `${disponibiliteColor(pk.nbPlacesLibres, pk.nbPlaces)}|${pk.nbPlacesLibres}`;
      let repere = reperes.get(pk.id);
      if (!repere) {
        repere = L.marker([pk.latitude, pk.longitude], { icon: iconeRepere(pk), riseOnHover: true }).addTo(carteRef.current);
        repere.on("click", () => onChoisirRef.current(repere.parking));
        reperes.set(pk.id, repere);
      } else {
        repere.setLatLng([pk.latitude, pk.longitude]);
        if (repere.apparence !== apparence) repere.setIcon(iconeRepere(pk));
      }
      repere.parking = pk;
      repere.apparence = apparence;
      repere.setZIndexOffset(actif ? 1000 : 0);
      const element = repere.getElement();
      element.classList.toggle("actif", actif);
      const pluriel = pk.nbPlacesLibres > 1 ? "s" : "";
      element.setAttribute("aria-label", `${pk.nom}, ${pk.nbPlacesLibres} place${pluriel} libre${pluriel}`);
      element.setAttribute("aria-current", actif);
    }
  }, [parkings, selection?.id]);

  // Point bleu : position du conducteur.
  useEffect(() => {
    if (!position) {
      pointConducteurRef.current?.remove();
      pointConducteurRef.current = null;
    } else if (pointConducteurRef.current) {
      pointConducteurRef.current.setLatLng([position.lat, position.lon]);
    } else {
      pointConducteurRef.current = L.marker([position.lat, position.lon], {
        icon: ICONE_CONDUCTEUR,
        interactive: false,
        keyboard: false,
        zIndexOffset: -1000,
      }).addTo(carteRef.current);
    }
  }, [position]);

  // Cadrage automatique sur les parkings affichés ; il est refait quand la recherche ou les filtres changent la liste.
  const limites = parkings.length > 0 ? L.latLngBounds(parkings.map((pk) => [pk.latitude, pk.longitude])) : null;
  // Le conducteur n'est cadré que s'il est à proximité (une position IP / VPN peut être à des km).
  const conducteurProche =
    position != null &&
    limites != null &&
    limites.getCenter().distanceTo([position.lat, position.lon]) <= DISTANCE_CADRAGE_CONDUCTEUR_M;
  const parkingsCadres = parkings.map((pk) => pk.id).join(",");
  useEffect(() => {
    if (!limites) return;
    if (conducteurProche) limites.extend([position.lat, position.lon]);
    const { haut, bas, cotes } = margesRef.current;
    carteRef.current.fitBounds(limites, {
      paddingTopLeft: [cotes, haut],
      paddingBottomRight: [cotes, bas],
      maxZoom: ZOOM_MAX_CADRAGE,
      animate: dejaCadreeRef.current,
    });
    dejaCadreeRef.current = true;
  }, [parkingsCadres, conducteurProche]);

  // Centrage sur le parking choisi ou sur le conducteur, au milieu de la partie de la carte laissée libre par les panneaux.
  useEffect(() => {
    if (!centre) return;
    const carte = carteRef.current;
    const { haut, bas } = margesRef.current;
    const zoom = Math.max(carte.getZoom(), ZOOM_MIN_CENTRAGE);
    const cible = carte.unproject(carte.project([centre.lat, centre.lon], zoom).add([0, (bas - haut) / 2]), zoom);
    carte.flyTo(cible, zoom, { duration: 0.5 });
  }, [centre]);

  return (
    <div style={{ position: "absolute", inset: 0, zIndex: 0, overflow: "hidden", background: theme.map }}>
      <style>{STYLES_CARTE}</style>
      <div
        ref={conteneurRef}
        className="carte-parkings"
        aria-label="Carte des parkings"
        style={{ position: "absolute", inset: 0, zIndex: 0, background: theme.map, "--bas-attribution": `${basAttribution}px` }}
      />

      {fondIndisponible && (
        <div
          role="status"
          style={{
            position: "absolute",
            left: "50%",
            top: marges.haut,
            transform: "translateX(-50%)",
            zIndex: 2,
            padding: "8px 14px",
            borderRadius: 999,
            background: theme.surface,
            color: theme.muted,
            fontSize: 12.5,
            fontWeight: 600,
            whiteSpace: "nowrap",
            boxShadow: "0 2px 8px rgba(18,21,28,0.12)",
          }}
        >
          Fond de carte indisponible (connexion internet requise)
        </div>
      )}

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
          <button onClick={() => carteRef.current.zoomIn()} aria-label="Zoomer" style={boutonZoom}>
            +
          </button>
          <button onClick={() => carteRef.current.zoomOut()} aria-label="Dézoomer" style={boutonZoom}>
            −
          </button>
        </div>
      </div>
    </div>
  );
}

function FicheParking({ parking, active, onSelection, favori, onFavori, flottante }) {
  const couleur = disponibiliteColor(parking.nbPlacesLibres, parking.nbPlaces);
  // Taux de remplissage : la barre se remplit à mesure que le parking se remplit.
  const pleinPct = parking.nbPlaces ? Math.round(((parking.nbPlaces - parking.nbPlacesLibres) / parking.nbPlaces) * 100) : 0;
  const pluriel = (nombre) => (nombre > 1 ? "s" : "");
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

      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "baseline", marginTop: 14 }}>
        <span style={{ fontSize: 14, fontWeight: 700, color: theme.ink }}>
          {parking.nbPlacesLibres} libre{pluriel(parking.nbPlacesLibres)}
        </span>
        <span style={{ fontSize: 12.5, color: theme.muted }}>{pleinPct}% plein</span>
      </div>
      <div
        role="progressbar"
        aria-label="Remplissage du parking"
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={pleinPct}
        style={{ marginTop: 8, height: 6, borderRadius: 999, background: "#EEF1F4", overflow: "hidden" }}
      >
        <div style={{ height: "100%", width: `${pleinPct}%`, background: couleur, borderRadius: 999 }} />
      </div>
      <div style={{ marginTop: 6, fontSize: 12, color: theme.muted }}>
        sur {parking.nbPlaces} place{pluriel(parking.nbPlaces)}
      </div>

      {active && (
        <div style={{ display: "flex", gap: 10, marginTop: 16 }}>
          <Link
            to={`/infos-parking/${parking.id}`}
            onClick={(e) => e.stopPropagation()}
            style={{
              ...boutonAction,
              background: theme.surface,
              color: theme.ink,
              border: `1px solid ${theme.borderStrong}`,
            }}
          >
            Infos parking
          </Link>
          <Link
            to={`/choisir-place?parkingId=${parking.id}`}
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
  const boutonRef = useRef(null);
  // La pastille du parking sélectionné reste visible dans la liste défilante (ex. sélection depuis la carte).
  useEffect(() => {
    if (active) boutonRef.current.scrollIntoView({ behavior: "smooth", block: "nearest", inline: "nearest" });
  }, [active]);

  return (
    <button
      ref={boutonRef}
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

/** Repère d'un parking : le « P » coloré selon la disponibilité et la pastille du nombre de places libres. */
function iconeRepere(parking) {
  const couleur = disponibiliteColor(parking.nbPlacesLibres, parking.nbPlaces);
  return L.divIcon({
    className: "repere-parking",
    iconSize: [34, 42],
    iconAnchor: [17, 42],
    html: `<div class="repere-corps">
      <svg width="34" height="42" viewBox="0 0 34 42" aria-hidden="true">
        <path d="M17 41C17 41 32 26.5 32 16C32 7.7 25.3 1 17 1C8.7 1 2 7.7 2 16C2 26.5 17 41 17 41Z" fill="${couleur}" stroke="#FFFFFF" stroke-width="2"/>
        <text x="17" y="21" text-anchor="middle" font-size="14" font-weight="800" fill="#FFFFFF" font-family="Arial, sans-serif">P</text>
      </svg>
      <span class="repere-places">${Number(parking.nbPlacesLibres)}</span>
    </div>`,
  });
}

/** Point bleu de la position du conducteur, avec un halo qui pulse doucement. */
const ICONE_CONDUCTEUR = L.divIcon({
  className: "point-conducteur",
  iconSize: [32, 32],
  iconAnchor: [16, 16],
  html: '<span class="point-halo"></span><span class="point-centre" role="img" aria-label="Votre position"></span>',
});

/** Styles de ce que Leaflet dessine lui-même (repères, point du conducteur, mention légale) : hors de portée des styles en ligne. */
const STYLES_CARTE = `
  .carte-parkings { font-family: inherit; }
  .carte-parkings:focus-visible { outline: 2px solid ${theme.accent}; outline-offset: -2px; }

  /* Fond légèrement adouci : les repères et les panneaux ressortent mieux sur les couleurs vives d'OpenStreetMap. */
  .carte-parkings .leaflet-tile-pane { filter: saturate(0.82) contrast(0.96) brightness(1.02); }

  .carte-parkings .leaflet-bottom.leaflet-left { bottom: var(--bas-attribution, 0px); }
  .carte-parkings .leaflet-control-attribution {
    margin: 0 0 8px 8px;
    padding: 2px 8px;
    border-radius: 999px;
    background: rgba(255, 255, 255, 0.88);
    color: ${theme.muted};
    font-size: 10.5px;
    line-height: 16px;
    box-shadow: 0 1px 3px rgba(18, 21, 28, 0.10);
  }
  .carte-parkings .leaflet-control-attribution a { color: ${theme.muted}; }

  .repere-parking { background: none; border: none; }
  .repere-parking:focus-visible { outline: 2px solid ${theme.accent}; outline-offset: 6px; border-radius: 10px; }
  .repere-corps {
    position: relative;
    transform-origin: bottom center;
    transition: transform 0.18s ease;
    filter: drop-shadow(0 2px 3px rgba(18, 21, 28, 0.28));
  }
  .repere-corps svg { display: block; }
  .repere-parking:hover .repere-corps { transform: scale(1.07); }
  .repere-parking.actif .repere-corps { transform: scale(1.18); }
  /* Pastille du nombre de places : au-dessus à droite du repère, avec un contour blanc pour ne pas se confondre avec lui. */
  .repere-places {
    position: absolute;
    bottom: 100%;
    left: 100%;
    transform: translate(-45%, 55%);
    min-width: 20px;
    box-sizing: border-box;
    padding: 2px 6px;
    border-radius: 999px;
    border: 2px solid #FFFFFF;
    background: ${theme.ink};
    color: #FFFFFF;
    font: 700 11px/14px ${POLICE};
    text-align: center;
    white-space: nowrap;
  }

  .point-conducteur { display: flex; align-items: center; justify-content: center; }
  .point-halo {
    position: absolute;
    inset: 0;
    border-radius: 50%;
    background: rgba(29, 111, 224, 0.22);
    animation: point-conducteur-halo 2.4s ease-out infinite;
  }
  .point-centre {
    position: relative;
    width: 14px;
    height: 14px;
    border-radius: 50%;
    background: ${theme.accent};
    border: 3px solid #FFFFFF;
    box-shadow: 0 1px 4px rgba(18, 21, 28, 0.3);
  }
  @keyframes point-conducteur-halo {
    0% { transform: scale(0.6); opacity: 1; }
    100% { transform: scale(1.5); opacity: 0; }
  }
  @media (prefers-reduced-motion: reduce) {
    .repere-corps { transition: none; }
    .point-halo { animation: none; }
  }
`;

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

function coords(pk) {
  return { lat: pk.latitude, lon: pk.longitude };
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
