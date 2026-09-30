/**
 * Écran : Carte + recherche de place
 * User Story : US1 – Localiser une place
 * Responsable : Mélissa Tefit
 *
 * Appelle GET /api/parkings (voir src/api.js) et affiche les parkings avec
 * leur disponibilité en temps réel, une recherche par nom/adresse, et un
 * bouton "Choisir" qui mène à la fiche place (US1 → parcours de sélection).
 */
import React, { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { fetchParkings } from "../api";
import { theme, disponibiliteColor } from "../theme";

// Filtres PMR / Électrique à ajouter quand l'API parkings exposera les types de places.
const FILTRES = [{ key: "libre", label: "Places libres" }];

export default function CarteRecherche() {
  const [parkings, setParkings] = useState([]);
  const [loading, setLoading] = useState(true);
  const [erreur, setErreur] = useState(null);
  const [recherche, setRecherche] = useState("");
  const [filtreActif, setFiltreActif] = useState("libre");

  useEffect(() => {
    let annule = false;

    async function charger() {
      setLoading(true);
      setErreur(null);
      try {
        const position = await obtenirPosition();
        const data = await fetchParkings(position ?? {});
        if (!annule) setParkings(data);
      } catch (err) {
        if (!annule) setErreur("Impossible de charger les parkings pour le moment.");
      } finally {
        if (!annule) setLoading(false);
      }
    }

    charger();
    return () => {
      annule = true;
    };
  }, []);

  const parkingsFiltres = useMemo(() => {
    const terme = recherche.trim().toLowerCase();
    return parkings.filter((pk) => {
      const matchTexte =
        !terme || pk.nom.toLowerCase().includes(terme) || pk.adresse.toLowerCase().includes(terme);
      const matchDisponibilite = filtreActif !== "libre" || pk.nbPlacesLibres > 0;
      return matchTexte && matchDisponibilite;
    });
  }, [parkings, recherche, filtreActif]);

  return (
    <div style={{ maxWidth: 480, margin: "0 auto", padding: 16, fontFamily: "-apple-system, Segoe UI, Roboto, Arial, sans-serif" }}>
      <h1 style={{ fontSize: 20, fontWeight: 800, color: theme.ink, margin: "4px 0 16px 0" }}>
        Trouver une place
      </h1>

      {/* Barre de recherche */}
      <div
        style={{
          display: "flex",
          alignItems: "center",
          gap: 10,
          background: theme.surface,
          border: `1px solid ${theme.border}`,
          borderRadius: 14,
          padding: "12px 14px",
          boxShadow: "0 4px 14px rgba(18,21,28,0.06)",
        }}
      >
        <SearchIcon />
        <label htmlFor="recherche-adresse" style={visuallyHidden}>
          Adresse ou zone
        </label>
        <input
          id="recherche-adresse"
          type="text"
          placeholder="Adresse, zone, parking..."
          value={recherche}
          onChange={(e) => setRecherche(e.target.value)}
          style={{
            flexGrow: 1,
            border: "none",
            outline: "none",
            fontSize: 15,
            color: theme.ink,
            background: "transparent",
          }}
        />
      </div>

      {/* Filtres */}
      <div style={{ display: "flex", gap: 8, marginTop: 10, flexWrap: "wrap" }}>
        {FILTRES.map((f) => {
          const actif = f.key === filtreActif;
          return (
            <button
              key={f.key}
              onClick={() => setFiltreActif(actif ? null : f.key)}
              style={{
                cursor: "pointer",
                padding: "8px 14px",
                borderRadius: 999,
                fontSize: 13,
                fontWeight: 600,
                background: actif ? theme.accent : theme.surface,
                color: actif ? "#FFFFFF" : theme.ink,
                border: `1px solid ${actif ? theme.accent : theme.borderStrong}`,
              }}
            >
              {f.label}
            </button>
          );
        })}
      </div>

      {/* Résultats */}
      <div style={{ marginTop: 18 }}>
        {loading && <EtatMessage>Recherche des parkings à proximité...</EtatMessage>}
        {!loading && erreur && <EtatMessage isErreur>{erreur}</EtatMessage>}
        {!loading && !erreur && parkingsFiltres.length === 0 && (
          <EtatMessage>Aucun parking ne correspond à votre recherche.</EtatMessage>
        )}

        <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
          {parkingsFiltres.map((pk) => (
            <ParkingCard key={pk.id} parking={pk} />
          ))}
        </div>
      </div>
    </div>
  );
}

function ParkingCard({ parking }) {
  const couleur = disponibiliteColor(parking.nbPlacesLibres, parking.nbPlaces);
  const ratioPct = parking.nbPlaces ? Math.round((parking.nbPlacesLibres / parking.nbPlaces) * 100) : 0;

  return (
    <div
      style={{
        background: theme.surface,
        border: `1px solid ${theme.border}`,
        borderRadius: 14,
        padding: 16,
      }}
    >
      <div style={{ display: "flex", alignItems: "flex-start", justifyContent: "space-between", gap: 8 }}>
        <div style={{ minWidth: 0 }}>
          <div style={{ fontSize: 15.5, fontWeight: 700, color: theme.ink }}>{parking.nom}</div>
          <div style={{ fontSize: 12.5, color: theme.muted, marginTop: 2 }}>
            {parking.adresse}
            {parking.distanceMetres != null ? ` · ${formatDistance(parking.distanceMetres)}` : ""}
          </div>
        </div>
        <div style={{ textAlign: "right", flexShrink: 0 }}>
          <div style={{ fontSize: 14, fontWeight: 800, color: couleur }}>
            {parking.nbPlacesLibres}/{parking.nbPlaces}
          </div>
          <div style={{ fontSize: 11, color: theme.mutedLight }}>libres</div>
        </div>
      </div>

      <div style={{ marginTop: 12, height: 6, borderRadius: 999, background: "#EEF1F4", overflow: "hidden" }}>
        <div style={{ height: "100%", width: `${ratioPct}%`, background: couleur, borderRadius: 999 }} />
      </div>

      <Link
        to={`/fiche-place/${parking.id}`}
        style={{
          display: "block",
          textAlign: "center",
          marginTop: 14,
          padding: 12,
          borderRadius: 11,
          background: theme.accent,
          color: "#FFFFFF",
          fontSize: 14,
          fontWeight: 700,
          textDecoration: "none",
        }}
      >
        Choisir
      </Link>
    </div>
  );
}

function EtatMessage({ children, isErreur }) {
  return (
    <div
      style={{
        padding: 16,
        borderRadius: 12,
        background: isErreur ? "#FEF2F2" : theme.bg,
        color: isErreur ? theme.danger : theme.muted,
        fontSize: 13.5,
        textAlign: "center",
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

const visuallyHidden = {
  position: "absolute",
  width: 1,
  height: 1,
  overflow: "hidden",
  clip: "rect(0 0 0 0)",
};

function formatDistance(metres) {
  return metres < 1000 ? `${metres} m` : `${(metres / 1000).toFixed(1)} km`;
}

/** Position du conducteur, si l'utilisateur autorise la géolocalisation ; sinon on ne filtre pas par distance. */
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
