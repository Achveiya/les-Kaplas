/**
 * Écran : Fiche place / parcours de sélection
 * User Story : US1 (parcours de sélection) – Localiser une place
 *              US3 (dimensions affichées) – Voir les dimensions de la place
 * Responsable : Mélissa Tefit (US1)
 *
 * Maquette : https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT → "4. Fiche place (US1 / US3)"
 *
 * Récupère le parking (GET /api/parkings/{id} : nom, tarif) et ses zones
 * (GET /api/parkings/{id}/zones), affiche les places de la zone choisie
 * (GET /api/zones/{id}/places) sur un plan, et permet de choisir une place
 * libre avant d'enchaîner vers le paiement (US2).
 *
 * Mise en page : téléphone / tablette = maquette (bouton fixé en bas) ;
 * ordinateur (≥ 900 px) = plan à gauche, fiche de la place et bouton à droite.
 */
import React, { useEffect, useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { fetchParking, fetchPlaces, fetchZones } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import useEstBureau from "../hooks/useEstBureau";
import { theme } from "../theme";

/** Taille d'une case de place sur le plan (au format téléphone), et marge intérieure du plan. */
const LARGEUR_PLACE = 30;
const HAUTEUR_PLACE = 34;
const MARGE_PLAN = 14;
/** Agrandissement du plan sur ordinateur, où la colonne du plan est bien plus large. */
const ECHELLE_PLAN_BUREAU = 1.6;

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
  const echellePlan = estBureau ? ECHELLE_PLAN_BUREAU : 1;
  const hauteurPlan = useMemo(
    () => (Math.max(120, ...places.map((p) => (p.positionY ?? 0) + HAUTEUR_PLACE)) + 2 * MARGE_PLAN + 20) * echellePlan,
    [places, echellePlan]
  );

  const boutonChoisir = placeActive && (
    <Link
      to={`/paiement?placeId=${placeActive.id}`}
      style={{
        display: "block",
        maxWidth: 448,
        margin: "0 auto",
        textAlign: "center",
        padding: 16,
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
  );

  return (
    <div style={{ minHeight: "100dvh", background: estBureau ? theme.bg : theme.surface }}>
      <div
        style={{
          maxWidth: estBureau ? 1040 : 560,
          margin: "0 auto",
          padding: estBureau ? "32px 32px 40px" : "16px 16px 110px",
          boxSizing: "border-box",
          fontFamily: "-apple-system, Segoe UI, Roboto, Arial, sans-serif",
        }}
      >
        {/* En-tête */}
        <div style={{ display: "flex", alignItems: "center", gap: 12, marginBottom: 16 }}>
          <Link to="/" aria-label="Retour à la carte" style={boutonRetour}>
            <BackIcon />
          </Link>
          <div style={{ minWidth: 0 }}>
            <div style={{ fontSize: 16, fontWeight: 700, color: theme.ink }}>{parking?.nom ?? "Choisir une place"}</div>
            {zoneActive && (
              <div style={{ fontSize: 12.5, color: theme.muted, marginTop: 1 }}>
                Niveau {zoneActive.niveau} · Zone {zoneActive.code}
              </div>
            )}
          </div>
        </div>

        <BandeauDemo style={{ marginBottom: 12 }} />

        {erreur && <Message isErreur>{erreur}</Message>}
        {!erreur && loading && places.length === 0 && <Message>Chargement du plan de la zone...</Message>}
        {!erreur && !loading && zones.length === 0 && <Message>Ce parking n'a pas encore de zone.</Message>}

        {!erreur && zones.length > 0 && (
          <>
            {/* Sélecteur de zone, si le parking en a plusieurs */}
            {zones.length > 1 && (
              <div style={{ display: "flex", gap: 8, marginBottom: 12, overflowX: "auto" }}>
                {zones.map((z) => {
                  const actif = z.id === zoneId;
                  return (
                    <button
                      key={z.id}
                      onClick={() => setZoneId(z.id)}
                      aria-pressed={actif}
                      style={{
                        flexShrink: 0,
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
                      Niveau {z.niveau} · Zone {z.code} · {z.nbPlacesLibres} libres
                    </button>
                  );
                })}
              </div>
            )}

            <div
              style={
                estBureau
                  ? { display: "grid", gridTemplateColumns: "minmax(0, 1.5fr) minmax(320px, 1fr)", gap: 24, alignItems: "start" }
                  : undefined
              }
            >
              {/* Plan de la zone */}
              <div
                style={{
                  position: "relative",
                  height: hauteurPlan,
                  borderRadius: 16,
                  border: estBureau ? `1px solid ${theme.border}` : "none",
                  background: theme.map,
                  overflow: "hidden",
                  opacity: loading ? 0.6 : 1,
                }}
              >
                {places.map((p) => (
                  <CasePlace
                    key={p.id}
                    place={p}
                    active={p.id === placeId}
                    echelle={echellePlan}
                    onClick={() => setPlaceId(p.id)}
                  />
                ))}
              </div>

              {/* Détail de la place choisie */}
              <div>
                {placeActive ? (
                  <>
                    <DetailPlace
                      place={placeActive}
                      zone={zoneActive}
                      tarifHoraire={parking?.tarifHoraire}
                      style={{ marginTop: estBureau ? 0 : 14, background: theme.surface }}
                    />
                    {estBureau && <div style={{ marginTop: 16 }}>{boutonChoisir}</div>}
                  </>
                ) : (
                  !loading && (
                    <div style={{ marginTop: estBureau ? 0 : 14 }}>
                      <Message>Aucune place libre dans cette zone pour le moment.</Message>
                    </div>
                  )
                )}
              </div>
            </div>
          </>
        )}

        {/* Action principale, fixée en bas de l'écran (téléphone / tablette) */}
        {placeActive && !estBureau && (
          <div
            style={{
              position: "fixed",
              left: 0,
              right: 0,
              bottom: 0,
              padding: "12px 16px calc(16px + env(safe-area-inset-bottom, 0px))",
              background: theme.surface,
            }}
          >
            {boutonChoisir}
          </div>
        )}
      </div>
    </div>
  );
}

function CasePlace({ place, active, echelle, onClick }) {
  const libre = place.statut === "LIBRE";
  const couleurs = !libre
    ? { fond: theme.placeOccupee, bord: theme.placeOccupeeBorder, texte: theme.placeOccupeeText }
    : active
      ? { fond: theme.accent, bord: theme.accent, texte: "#FFFFFF" }
      : { fond: theme.surface, bord: theme.placeLibreBorder, texte: theme.accent };

  return (
    <button
      disabled={!libre}
      onClick={onClick}
      aria-pressed={active}
      aria-label={`Place ${place.numero}, ${libre ? "libre" : "occupée"}, type ${formatType(place.type)}`}
      style={{
        cursor: libre ? "pointer" : "not-allowed",
        position: "absolute",
        left: (MARGE_PLAN + (place.positionX ?? 0)) * echelle,
        top: (MARGE_PLAN + (place.positionY ?? 0)) * echelle,
        width: LARGEUR_PLACE * echelle,
        height: HAUTEUR_PLACE * echelle,
        padding: 0,
        borderRadius: 5,
        background: couleurs.fond,
        border: `2px solid ${couleurs.bord}`,
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        fontSize: 9 * echelle,
        fontWeight: 700,
        color: couleurs.texte,
      }}
    >
      {place.numero}
    </button>
  );
}

function DetailPlace({ place, zone, tarifHoraire, style }) {
  return (
    <div
      style={{
        padding: 16,
        borderRadius: 16,
        border: `1px solid ${theme.border}`,
        display: "flex",
        flexDirection: "column",
        gap: 12,
        ...style,
      }}
    >
      <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between" }}>
        <div style={{ fontSize: 18, fontWeight: 700, color: theme.ink }}>Place {place.numero}</div>
        <span
          style={{
            padding: "5px 10px",
            borderRadius: 999,
            background: theme.successBg,
            color: theme.successText,
            fontSize: 12,
            fontWeight: 700,
          }}
        >
          Libre
        </span>
      </div>

      <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
        <Badge>{formatType(place.type)}</Badge>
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
            paddingTop: 12,
            borderTop: `1px solid ${theme.border}`,
          }}
        >
          <span style={{ fontSize: 13.5, color: theme.muted }}>Tarif</span>
          <span style={{ fontSize: 15, fontWeight: 700, color: theme.ink }}>{formatTarif(tarifHoraire)} / h</span>
        </div>
      )}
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
    <div style={{ padding: "5px 10px", borderRadius: 8, background: theme.chip, color: theme.muted, fontSize: 12, fontWeight: 700 }}>
      {children}
    </div>
  );
}

function Stat({ label, value }) {
  return (
    <div style={{ textAlign: "center", padding: "10px 4px", borderRadius: 10, background: theme.stat }}>
      <div style={{ fontSize: 15, fontWeight: 700, color: theme.ink }}>{value}</div>
      <div style={{ fontSize: 11, color: theme.placeOccupeeText, marginTop: 2 }}>{label}</div>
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

const boutonRetour = {
  width: 38,
  height: 38,
  borderRadius: 10,
  background: theme.chip,
  display: "flex",
  alignItems: "center",
  justifyContent: "center",
  flexShrink: 0,
};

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
