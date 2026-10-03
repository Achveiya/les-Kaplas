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
import { useParams } from "react-router-dom";
import { fetchParking, fetchPlaces, fetchZones } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import {
  AucunePlaceLibre,
  BarreChoix,
  BoutonChoisir,
  DetailPlace,
  DetailSquelette,
  EnTete,
  Legende,
  Message,
  Onglets,
  PlanSquelette,
  PlanZone,
  POLICE,
  STYLES_FICHE,
} from "../components/PlanPlaces";
import useEstBureau from "../hooks/useEstBureau";
import { theme } from "../theme";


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

  return (
    <div style={{ minHeight: "100dvh", background: theme.bg, fontFamily: POLICE }}>
      <style>{STYLES_FICHE}</style>
      <div className="fiche-page">
        <EnTete titre="Choisir une place" parking={parking} niveau={zoneActive?.niveau} zone={zoneActive?.code} />

        <BandeauDemo style={{ marginBottom: 12 }} />

        {erreur && <Message isErreur>{erreur}</Message>}
        {!erreur && !loading && zones.length === 0 && <Message>Ce parking n'a pas encore de zone.</Message>}

        {!erreur && (premierChargement || zones.length > 0) && (
          <>
            {zones.length > 1 && (
              <Onglets
                label="Zones du parking"
                options={zones.map((z) => ({ cle: z.id, libelle: `Niveau ${z.niveau} · Zone ${z.code}`, nbLibres: z.nbPlacesLibres }))}
                actif={zoneId}
                onChoisir={setZoneId}
              />
            )}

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
                    {estBureau && <BoutonChoisir place={placeActive} />}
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
      {placeActive && !estBureau && <BarreChoix place={placeActive} tarifHoraire={parking?.tarifHoraire} />}
    </div>
  );
}
