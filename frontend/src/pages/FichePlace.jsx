/**
 * Écran : Fiche place / parcours de sélection
 * User Story : US1 (parcours de sélection) – Localiser une place
 *              US3 (dimensions affichées) – Voir les dimensions de la place
 * Responsable : Mélissa Tefit (US1)
 *
 * Récupère les zones du parking choisi (GET /api/parkings/{id}/zones), affiche
 * les places de la première zone (GET /api/zones/{id}/places) sur un plan,
 * et permet de choisir une place libre avant d'enchaîner vers le paiement (US2).
 */
import React, { useEffect, useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { fetchPlaces, fetchZones } from "../api";
import { theme } from "../theme";

export default function FichePlace() {
  const { parkingId } = useParams();

  const [zones, setZones] = useState([]);
  const [zoneId, setZoneId] = useState(null);
  const [places, setPlaces] = useState([]);
  const [placeId, setPlaceId] = useState(null);
  const [loading, setLoading] = useState(true);
  const [erreur, setErreur] = useState(null);

  // 1. Charger les zones du parking, sélectionner la première par défaut.
  useEffect(() => {
    let annule = false;
    setLoading(true);
    setErreur(null);

    fetchZones(parkingId)
      .then((data) => {
        if (annule) return;
        setZones(data);
        setZoneId(data[0]?.id ?? null);
        if (data.length === 0) setLoading(false);
      })
      .catch(() => {
        if (!annule) {
          setErreur("Impossible de charger les zones de ce parking.");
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

  if (loading) {
    return <Conteneur><Message>Chargement du plan de la zone...</Message></Conteneur>;
  }
  if (erreur) {
    return <Conteneur><Message isErreur>{erreur}</Message></Conteneur>;
  }

  return (
    <Conteneur>
      <div style={{ display: "flex", alignItems: "center", gap: 12, marginBottom: 12 }}>
        <Link to="/" aria-label="Retour à la carte" style={boutonRetour}>
          <BackIcon />
        </Link>
        <div>
          <div style={{ fontSize: 15, fontWeight: 700, color: theme.ink }}>Choisir une place</div>
          <div style={{ fontSize: 12.5, color: theme.muted }}>{zoneActive?.nom ?? "Zone"}</div>
        </div>
      </div>

      {/* Sélecteur de zone, si le parking en a plusieurs */}
      {zones.length > 1 && (
        <div style={{ display: "flex", gap: 8, marginBottom: 14, flexWrap: "wrap" }}>
          {zones.map((z) => {
            const actif = z.id === zoneId;
            return (
              <button
                key={z.id}
                onClick={() => setZoneId(z.id)}
                style={{
                  cursor: "pointer",
                  padding: "8px 14px",
                  borderRadius: 999,
                  fontSize: 13,
                  fontWeight: 700,
                  background: actif ? theme.accent : theme.surface,
                  color: actif ? "#FFFFFF" : theme.ink,
                  border: `1px solid ${actif ? theme.accent : theme.borderStrong}`,
                }}
              >
                {z.nom} · {z.nbPlacesLibres}/{z.nbPlaces}
              </button>
            );
          })}
        </div>
      )}

      {/* Plan de la zone */}
      <div
        style={{
          position: "relative",
          height: 180,
          borderRadius: 14,
          background: "#E7EDF2",
          overflow: "hidden",
        }}
      >
        {places.map((p) => {
          const libre = p.statut === "LIBRE";
          const active = p.id === placeId;
          return (
            <button
              key={p.id}
              disabled={!libre}
              onClick={() => setPlaceId(p.id)}
              aria-label={`Place ${p.numero}, ${libre ? "libre" : "occupée"}, type ${p.type}`}
              style={{
                cursor: libre ? "pointer" : "not-allowed",
                position: "absolute",
                left: MARGE_PLAN + p.positionX,
                top: MARGE_PLAN + p.positionY,
                width: 26,
                height: 34,
                borderRadius: 5,
                background: !libre ? "#D0D6DD" : active ? theme.accent : "#FFFFFF",
                border: `2px solid ${!libre ? "#C7CDD5" : active ? theme.accent : "#AFC8EE"}`,
                display: "flex",
                alignItems: "center",
                justifyContent: "center",
                fontSize: 9,
                fontWeight: 700,
                color: !libre ? "#8B95A1" : active ? "#FFFFFF" : theme.accent,
              }}
            >
              {p.numero}
            </button>
          );
        })}
      </div>

      {/* Détail de la place choisie */}
      {placeActive ? (
        <div
          style={{
            marginTop: 14,
            padding: 16,
            borderRadius: 14,
            border: `1px solid ${theme.border}`,
            display: "flex",
            flexDirection: "column",
            gap: 12,
          }}
        >
          <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between" }}>
            <div style={{ fontSize: 18, fontWeight: 700, color: theme.ink }}>Place {placeActive.numero}</div>
            <span
              style={{
                padding: "5px 10px",
                borderRadius: 999,
                background: theme.successBg,
                color: "#16803D",
                fontSize: 12,
                fontWeight: 700,
              }}
            >
              Libre
            </span>
          </div>

          <div style={{ display: "flex", gap: 10 }}>
            <Badge>{formatType(placeActive.type)}</Badge>
            <Badge>{zoneActive?.nom}</Badge>
          </div>

          <div style={{ display: "grid", gridTemplateColumns: "repeat(3, minmax(0, 1fr))", gap: 10 }}>
            <Stat label="Longueur" value={`${placeActive.longueur.toFixed(1)} m`} />
            <Stat label="Largeur" value={`${placeActive.largeur.toFixed(1)} m`} />
            <Stat label="Hauteur max" value={placeActive.hauteurMax ? `${placeActive.hauteurMax.toFixed(1)} m` : "—"} />
          </div>

          <Link
            to={`/paiement?placeId=${placeActive.id}`}
            style={{
              display: "block",
              textAlign: "center",
              marginTop: 4,
              padding: 15,
              borderRadius: 12,
              background: theme.accent,
              color: "#FFFFFF",
              fontSize: 15,
              fontWeight: 700,
              textDecoration: "none",
            }}
          >
            Choisir cette place
          </Link>
        </div>
      ) : (
        <Message>Aucune place libre dans cette zone pour le moment.</Message>
      )}
    </Conteneur>
  );
}

function Conteneur({ children }) {
  return (
    <div style={{ maxWidth: 480, margin: "0 auto", padding: 16, fontFamily: "-apple-system, Segoe UI, Roboto, Arial, sans-serif" }}>
      {children}
    </div>
  );
}

function Message({ children, isErreur }) {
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

function Badge({ children }) {
  return (
    <div style={{ padding: "5px 10px", borderRadius: 8, background: "#F3F5F8", color: theme.muted, fontSize: 12, fontWeight: 600 }}>
      {children}
    </div>
  );
}

function Stat({ label, value }) {
  return (
    <div style={{ textAlign: "center", padding: "10px 4px", borderRadius: 10, background: "#F7F9FA" }}>
      <div style={{ fontSize: 15, fontWeight: 700, color: theme.ink }}>{value}</div>
      <div style={{ fontSize: 11, color: "#8B95A1" }}>{label}</div>
    </div>
  );
}

function BackIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke={theme.ink} strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
      <polyline points="15 18 9 12 15 6" />
    </svg>
  );
}

/** Marge intérieure du plan, pour que les places en position 0 ne collent pas au bord. */
const MARGE_PLAN = 14;

const boutonRetour = {
  width: 36,
  height: 36,
  borderRadius: 10,
  background: "#F3F5F8",
  display: "flex",
  alignItems: "center",
  justifyContent: "center",
  flexShrink: 0,
};

function formatType(type) {
  const noms = { STANDARD: "Standard", PMR: "PMR", ELECTRIQUE: "Électrique", MOTO: "Moto" };
  return noms[type] ?? type;
}
