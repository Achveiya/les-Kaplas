/**
 * Écran : Choisir une place
 * User Story : US1 (bouton "Choisir" de la carte) / US6 – Consulter le plan du parking /
 *              US3 – Consulter les dimensions de la place (SCRUM-9)
 * Responsable : Mélissa Tefit (plan et sélection d'une place) ; US6 : Daniel Murugarajah
 * Concept du plan : prototype d'Achveiya Appudurai (demo/plan-parking/). L'écran en reprend la navigation
 *           "Précédent / liste des parkings / Suivant", la route et les flèches d'entrée / sortie, les places
 *           vertes (libres) et rouges (occupées) cliquables, et le compteur "Places libres : x / y",
 *           redessinés dans le style clair du reste de l'application.
 *
 * Maquette de référence : artboard "11. Plan du parking (US6)"
 *
 * Affiche, niveau par niveau, toutes les places du parking d'après les données réelles :
 * GET /api/parkings/{id} (nom, tarif), GET /api/parkings/{id}/zones (zones et niveaux) et
 * GET /api/zones/{id}/places (statut, type et position de chaque place sur le plan).
 * La place du stationnement en cours du conducteur (GET /api/stationnements/{id}) porte l'étiquette "Vous".
 * Une place libre se choisit d'un clic, puis "Choisir cette place" mène au paiement (US2), ou
 * "Réserver cette place" à sa réservation pour plus tard (US5, Reservation.jsx).
 * La place que le conducteur connecté a réservée (GET /api/reservations) porte l'étiquette "Réservée".
 *
 * US3 : la fiche de la place choisie affiche sa longueur, sa largeur et sa hauteur maximale, et dit si elle est
 * adaptée au véhicule du conducteur (GET /api/vehicule pour son gabarit ; le serveur compare et renvoie
 * "compatibilite" avec chaque place). Si elle est trop petite, la fiche dit pourquoi et propose la place libre
 * et adaptée la plus proche. Sans dimensions de véhicule connues, rien n'est affirmé.
 *
 * Adresse de l'écran : /choisir-place?parkingId=1 (l'ancienne adresse /plan-parking y redirige).
 *
 * Mise en page : le plan à gauche et la fiche de la place à droite sur ordinateur ; une colonne sur
 * téléphone / tablette, avec le bouton fixé en bas de l'écran une fois la place choisie.
 */
import React, { useEffect, useMemo, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { fetchParking, fetchParkings, fetchPlaces, fetchStationnement, fetchVehicule, fetchZones } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import {
  BoutonChoisir,
  BoutonReserver,
  EclairIcon,
  formatMetres,
  formatTarif,
  formatType,
  Onglets,
  PlanSquelette,
  PlanZone,
  PmrIcon,
  POLICE,
  STYLES_FICHE,
} from "../components/PlanPlaces";
import { lireStationnementId } from "../components/Stationnement";
import { peutControler } from "../controle";
import { fetchMesReservations, reservationEnCours } from "../reservations";
import { useSession } from "../session";
import { theme } from "../theme";

export default function ChoisirPlace() {
  const [parametres, setParametres] = useSearchParams();
  const parkingId = parametres.get("parkingId");
  const stationnementId = lireStationnementId(parametres);

  const [parkings, setParkings] = useState([]);
  const [parking, setParking] = useState(null);
  const [zones, setZones] = useState([]);
  const [stationnement, setStationnement] = useState(null);
  const [niveau, setNiveau] = useState(null);
  /** Places du niveau affiché, zone par zone : [{ zone, places }]. */
  const [plan, setPlan] = useState([]);
  const [placeId, setPlaceId] = useState(null);
  /** Le véhicule du conducteur (US3), pour rappeler son gabarit à côté des dimensions de la place. */
  const [vehicule, setVehicule] = useState(null);
  /** La réservation en cours du conducteur connecté (US5), pour la repérer sur le plan. */
  const [maReservation, setMaReservation] = useState(null);
  const session = useSession();
  const conducteurConnecte = session != null && !peutControler(session.utilisateur);

  //const [notification, setNotification] = useState(null);

  useEffect(() => {
    if (!conducteurConnecte) {
      setMaReservation(null);
      return undefined;
    }
    let annule = false;
    fetchMesReservations()
      .then((reservations) => {
        if (!annule) setMaReservation(reservationEnCours(reservations) ?? null);
      })
      // Sans la liste, le plan reste utilisable : la place réservée y apparaît simplement comme non libre.
      .catch(() => {});
    return () => {
      annule = true;
    };
  }, [conducteurConnecte]);
  const [loading, setLoading] = useState(true);
  const [erreur, setErreur] = useState(null);

  // // Fonction pour afficher le toast
  // const afficherNotification = (message, type = "success") => {
  //   setNotification({ message, type });
  //   setTimeout(() => {
  //     setNotification(null);
  //   }, 5000); // Disparaît au bout de 5 secondes
  // };

  // Liste des parkings, pour passer de l'un à l'autre depuis le plan.
  useEffect(() => {
    let annule = false;
    fetchParkings()
      .then((data) => {
        if (!annule) setParkings([...data].sort((a, b) => a.id - b.id));
      })
      .catch(() => {});
    return () => {
      annule = true;
    };
  }, []);

  useEffect(() => {
    let annule = false;
    fetchVehicule()
      .then((data) => {
        if (!annule) setVehicule(data);
      })
      .catch(() => {});
    return () => {
      annule = true;
    };
  }, []);

  // 1. Charger le parking, ses zones et le stationnement en cours du conducteur (s'il en a un).
  useEffect(() => {
    if (!parkingId) {
      setLoading(false);
      return;
    }
    let annule = false;
    setLoading(true);
    setErreur(null);

    Promise.all([fetchParking(parkingId), fetchZones(parkingId), fetchStationnement(stationnementId).catch(() => null)])
      .then(([parkingData, zonesData, stationnementData]) => {
        if (annule) return;
        const maZone = zoneDuStationnement(stationnementData, parkingData, zonesData);
        setParking(parkingData);
        setZones(zonesData);
        setStationnement(maZone ? stationnementData : null);
        // Le plan s'ouvre sur le niveau où le conducteur est garé, sinon sur le niveau le plus haut.
        setNiveau(maZone?.niveau ?? niveauxDe(zonesData)[0] ?? null);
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
  }, [parkingId, stationnementId]);

  // 2. Charger les places de toutes les zones du niveau affiché.
  useEffect(() => {
    if (niveau == null) return;
    let annule = false;
    const zonesDuNiveau = zones.filter((z) => z.niveau === niveau);
    setLoading(true);
    setPlaceId(null);

    Promise.all(zonesDuNiveau.map((zone) => fetchPlaces(zone.id).then((places) => ({ zone, places }))))
      .then((data) => {
        if (!annule) setPlan(data);
      })
      .catch(() => {
        if (!annule) setErreur("Impossible de charger les places de ce niveau.");
      })
      .finally(() => {
        if (!annule) setLoading(false);
      });

    return () => {
      annule = true;
    };
  }, [zones, niveau]);

  const niveaux = useMemo(() => niveauxDe(zones), [zones]);
  const toutesLesPlaces = plan.flatMap((p) => p.places);
  const nbLibres = toutesLesPlaces.filter((p) => p.statut === "LIBRE").length;
  const premierChargement = loading && plan.length === 0;

  // "Votre place" : la place du stationnement en cours, retrouvée par sa zone et son numéro.
  const maZone = zoneDuStationnement(stationnement, parking, zones);
  const maPlace = plan.find((p) => p.zone.id === maZone?.id)?.places.find((p) => p.numero === stationnement?.place) ?? null;

  const selection = plan.flatMap((p) => p.places.map((place) => ({ place, zone: p.zone }))).find((s) => s.place.id === placeId) ?? null;

  // US3 - Si la place choisie n'est pas adaptée au véhicule, la place libre et adaptée la plus proche sur le plan.
  const autrePlace = selection && estNonAdaptee(selection.place) ? placeAdapteeLaPlusProche(selection.place, toutesLesPlaces) : null;

  function ouvrirParking(id) {
    setParametres({ parkingId: id }, { replace: true });
  }

  return (
    <div className="choix-fond">
      <style>{STYLES_FICHE + STYLES_CHOIX}</style>
      <div className={`choix-page${selection ? " choix-page--selection" : ""}`}>
        <nav aria-label="Fil d'Ariane" className="choix-ariane">
          <Link to="/">Parkings</Link>
          {parking && (
            <>
              <span aria-hidden="true">›</span>
              <Link to={`/infos-parking/${parking.id}`}>{parking.nom}</Link>
            </>
          )}
          <span aria-hidden="true">›</span>
          <span aria-current="page">Choisir une place</span>
        </nav>

        {/* {notification && (
          <div className={`choix-toast choix-toast--${notification.type}`} role="alert">
            <span>{notification.message}</span>
            <button type="button" onClick={() => setNotification(null)}>✕</button>
          </div>
        )} */}

        <header className="choix-entete">
          <h1>Choisir une place</h1>
          <NavigationParkings parkings={parkings} parkingId={parkingId} onChoisir={ouvrirParking} />
        </header>

        <BandeauDemo style={{ marginBottom: 16 }} />

        {!parkingId ? (
          <p className="choix-carte choix-message">
            Choisissez un parking sur la carte pour afficher son plan. <Link to="/">Retour à la carte</Link>
          </p>
        ) : erreur ? (
          <p className="choix-carte choix-message" role="alert">
            {erreur} <Link to="/">Retour à la carte</Link>
          </p>
        ) : (
          <div className="choix-colonnes">
            {/* Plan du niveau */}
            <section className="choix-carte choix-plan" aria-busy={loading}>
              <div className="choix-plan-tete">
                {niveaux.length > 1 ? (
                  <Onglets
                    label="Niveaux du parking"
                    options={niveaux.map((n) => ({
                      cle: n,
                      libelle: `Niveau ${n}`,
                      nbLibres: zones.filter((z) => z.niveau === n).reduce((total, z) => total + z.nbPlacesLibres, 0),
                    }))}
                    actif={niveau}
                    onChoisir={setNiveau}
                  />
                ) : (
                  <h2>{niveau != null ? `Niveau ${niveau}` : "Plan"}</h2>
                )}
                {!premierChargement && (
                  <div className="choix-compteur" role="status">
                    Places libres : <strong>{nbLibres}</strong> / {toutesLesPlaces.length}
                  </div>
                )}
              </div>

              <div className="choix-surface" style={{ opacity: loading && !premierChargement ? 0.55 : 1 }}>
                <AccesPlan />
                {premierChargement ? (
                  <PlanSquelette />
                ) : toutesLesPlaces.length === 0 ? (
                  <p className="choix-vide">Ce niveau n'a pas encore de place.</p>
                ) : (
                  plan.map(({ zone, places }) => (
                    <React.Fragment key={zone.id}>
                      {plan.length > 1 && <div className="fiche-zone-titre">Zone {zone.code}</div>}
                      <PlanZone
                        places={places}
                        placeId={placeId}
                        maPlaceId={maPlace?.id}
                        placeReserveeId={maReservation?.placeId}
                        zone={zone}
                        onChoisir={setPlaceId}
                        sansCadre
                      />
                    </React.Fragment>
                  ))
                )}
              </div>
            </section>

            {/* Fiche de la place choisie, ou le parking en bref */}
            <aside className="choix-lateral">
              {selection ? (
                <FichePlaceChoisie
                  place={selection.place}
                  zone={selection.zone}
                  tarifHoraire={parking?.tarifHoraire}
                  vehicule={vehicule}
                  autrePlace={autrePlace}
                  onChoisir={setPlaceId}
                  onFermer={() => setPlaceId(null)}
                />
              ) : (
                parking && (
                  <ResumeParking
                    parking={parking}
                    niveaux={niveaux}
                    nbLibresNiveau={premierChargement ? null : nbLibres}
                    maPlace={maZone ? { numero: stationnement.place, niveau: maZone.niveau, stationnementId: stationnement.id } : null}
                    maReservation={maReservation && String(maReservation.parkingId) === String(parking.id) ? maReservation : null}
                  />
                )
              )}
            </aside>
          </div>
        )}
      </div>

      {/* Téléphone / tablette : la place choisie et le bouton restent sous le doigt */}
      {selection && (
        <div className="choix-barre">
          <div>
            <div className="choix-barre-place">
              <strong>
                Place {selection.place.numero}
                {estNonAdaptee(selection.place) && <em> · non adaptée</em>}
              </strong>
              {parking?.tarifHoraire != null && <span>{formatTarif(parking.tarifHoraire)} / h</span>}
            </div>
            <BoutonReserver place={selection.place} />
          </div>
          <div>
            <BoutonChoisir place={selection.place} />
          </div>
        </div>
      )}
    </div>
  );
}

/** Navigation du prototype : "◄ Précédent", liste des parkings, "Suivant ►". */
function NavigationParkings({ parkings, parkingId, onChoisir }) {
  const index = parkings.findIndex((pk) => String(pk.id) === String(parkingId));
  if (index === -1 || parkings.length < 2) return null;
  const voisin = (pas) => parkings[(index + pas + parkings.length) % parkings.length].id;

  return (
    <nav className="choix-navigation" aria-label="Changer de parking">
      <button onClick={() => onChoisir(voisin(-1))} aria-label="Parking précédent">
        ◄ <span>Précédent</span>
      </button>
      <select value={parkingId} onChange={(e) => onChoisir(e.target.value)} aria-label="Parking affiché">
        {parkings.map((pk) => (
          <option key={pk.id} value={pk.id}>
            {pk.nom}
          </option>
        ))}
      </select>
      <button onClick={() => onChoisir(voisin(1))} aria-label="Parking suivant">
        <span>Suivant</span> ►
      </button>
    </nav>
  );
}

/** Route d'accès en haut du plan, avec la flèche verte d'entrée et la flèche rouge de sortie. */
function AccesPlan() {
  return (
    <div className="choix-acces" aria-hidden="true">
      <span style={{ color: theme.successText }}>
        <b>↓</b> Entrée
      </span>
      <span className="choix-route" />
      <span style={{ color: theme.planOccupeeTexte }}>
        Sortie <b>↑</b>
      </span>
    </div>
  );
}

/** Carte affichée tant qu'aucune place n'est choisie : le parking en bref, et comment choisir une place. */
function ResumeParking({ parking, niveaux, nbLibresNiveau, maPlace, maReservation }) {
  return (
    <section className="choix-carte choix-resume">
      <div>
        <div className="choix-surtitre">Parking</div>
        <h2>{parking.nom}</h2>
        <p className="choix-adresse">{parking.adresse}</p>
      </div>

      <dl className="choix-chiffres">
        <div>
          <dd>
            {parking.nbPlacesLibres} <small>/ {parking.nbPlaces}</small>
          </dd>
          <dt>Places libres</dt>
        </div>
        {parking.tarifHoraire != null && (
          <div>
            <dd>{formatTarif(parking.tarifHoraire)}</dd>
            <dt>Par heure</dt>
          </div>
        )}
        <div>
          <dd>{niveaux.length}</dd>
          <dt>Niveau{niveaux.length > 1 ? "x" : ""}</dt>
        </div>
      </dl>

      {maPlace && (
        <div className="choix-ma-place">
          <span>
            Votre place : <strong>{maPlace.numero}</strong> · Niveau {maPlace.niveau}
          </span>
          <Link to={`/stationnement-actif?stationnementId=${maPlace.stationnementId}`}>Voir mon stationnement</Link>
        </div>
      )}

      {maReservation && (
        <div className="choix-ma-place">
          <span>
            Votre réservation : place <strong>{maReservation.place}</strong> · Niveau {maReservation.niveau}
          </span>
          <Link to={`/reservation-detail?id=${maReservation.id}`}>Voir ma réservation</Link>
        </div>
      )}

      <p className="choix-invite" role="status">
        {nbLibresNiveau === 0
          ? niveaux.length > 1
            ? "Aucune place libre à ce niveau : changez de niveau ou de parking."
            : "Aucune place libre : passez à un autre parking avec Précédent / Suivant."
          : "Choisissez une place libre sur le plan pour voir ses détails, la payer ou la réserver pour plus tard."}
      </p>

      <Link to={`/infos-parking/${parking.id}`} className="choix-lien">
        Voir les infos du parking
      </Link>
    </section>
  );
}

/** US3 - La place est comparée au véhicule par le serveur : "compatibilite" vaut ADAPTEE, ou la raison du refus. */
function estNonAdaptee(place) {
  return place.compatibilite != null && place.compatibilite !== "ADAPTEE";
}

/** La place libre et adaptée la plus proche de la place donnée sur le plan ; null s'il n'y en a pas à ce niveau. */
function placeAdapteeLaPlusProche(place, places) {
  const distance = (autre) => Math.hypot((autre.positionX ?? 0) - (place.positionX ?? 0), (autre.positionY ?? 0) - (place.positionY ?? 0));
  return (
    places
      .filter((autre) => autre.id !== place.id && autre.statut === "LIBRE" && autre.compatibilite === "ADAPTEE")
      .sort((a, b) => distance(a) - distance(b))[0] ?? null
  );
}

/** Pourquoi la place ne convient pas, avec les deux mesures comparées. */
function motifNonAdaptee(place, vehicule) {
  const mesures = {
    TROP_COURTE: ["trop courte", place.longueur, vehicule?.longueur, "de long"],
    TROP_ETROITE: ["trop étroite", place.largeur, vehicule?.largeur, "de large"],
    TROP_BASSE: ["trop basse", place.hauteurMax, vehicule?.hauteur, "de haut"],
  }[place.compatibilite];
  if (!mesures) return null;
  const [defaut, cotePlace, coteVehicule, unite] = mesures;
  return coteVehicule != null
    ? `Place ${defaut} : ${formatMetres(cotePlace)} pour un véhicule de ${formatMetres(coteVehicule)} ${unite}.`
    : `Place ${defaut} pour votre véhicule.`;
}

/** US3 - La place est-elle adaptée au véhicule du conducteur ? Sinon, pourquoi, et quelle autre place prendre. */
function CompatibiliteVehicule({ place, vehicule, autrePlace, onChoisir }) {
  if (place.compatibilite == null) return null;
  const gabarit =
    vehicule?.longueur != null && vehicule?.largeur != null
      ? `${vehicule.immatriculation} · ${formatMetres(vehicule.longueur)} × ${formatMetres(vehicule.largeur)}${vehicule.hauteur != null ? ` · hauteur ${formatMetres(vehicule.hauteur)}` : ""}`
      : null;

  if (!estNonAdaptee(place)) {
    return (
      <div className="choix-compat choix-compat--oui">
        <strong>
          <CocheIcon /> Adaptée à votre véhicule
        </strong>
        {gabarit && <span>{gabarit}</span>}
      </div>
    );
  }
  return (
    <div className="choix-compat choix-compat--non" role="status">
      <strong>
        <AttentionIcon /> Non adaptée à votre véhicule
      </strong>
      <span>{motifNonAdaptee(place, vehicule)}</span>
      {gabarit && <span>{gabarit}</span>}
      {autrePlace ? (
        <button type="button" onClick={() => onChoisir(autrePlace.id)}>
          Voir la place {autrePlace.numero}, adaptée
        </button>
      ) : (
        <span>Aucune autre place adaptée n'est libre à ce niveau : changez de niveau ou de parking.</span>
      )}
    </div>
  );
}

function CocheIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <polyline points="5 12.5 10 17.5 19 7" />
    </svg>
  );
}

function AttentionIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M12 4 2.5 20h19L12 4z" />
      <line x1="12" y1="10" x2="12" y2="14.5" />
      <line x1="12" y1="17.5" x2="12" y2="17.6" />
    </svg>
  );
}

/** La place choisie : type, dimensions, adaptation au véhicule (US3), tarif et bouton vers le paiement. */
function FichePlaceChoisie({ place, zone, tarifHoraire, vehicule, autrePlace, onChoisir, onFermer }) {
  return (
    // La clé relance la courte animation d'apparition à chaque changement de place.
    <section key={place.id} className="choix-carte choix-fiche" aria-live="polite">
      <div className="choix-fiche-tete">
        <div>
          <div className="choix-surtitre">Place sélectionnée</div>
          <div className="choix-numero">{place.numero}</div>
        </div>
        <button onClick={onFermer} aria-label="Annuler le choix de la place" className="choix-fermer">
          ✕
        </button>
      </div>

      <div className="choix-badges">
        <span>
          {place.type === "PMR" && <PmrIcon />}
          {place.type === "ELECTRIQUE" && <EclairIcon />}
          {formatType(place.type)}
        </span>
        <span>
          Zone {zone.code} · Niveau {zone.niveau}
        </span>
        <span className="choix-badge-libre">Libre</span>
      </div>

      <dl className="choix-chiffres">
        <div>
          <dd>{formatMetres(place.longueur)}</dd>
          <dt>Longueur</dt>
        </div>
        <div>
          <dd>{formatMetres(place.largeur)}</dd>
          <dt>Largeur</dt>
        </div>
        <div>
          <dd>{place.hauteurMax ? formatMetres(place.hauteurMax) : "—"}</dd>
          <dt>Hauteur max</dt>
        </div>
      </dl>

      <CompatibiliteVehicule place={place} vehicule={vehicule} autrePlace={autrePlace} onChoisir={onChoisir} />

      {tarifHoraire != null && (
        <div className="choix-tarif">
          <span>Tarif</span>
          <strong>
            {formatTarif(tarifHoraire)} <small>/ h</small>
          </strong>
        </div>
      )}

      <div className="choix-fiche-action">
        <BoutonChoisir place={place} />
        <BoutonReserver place={place} />
        <p>« Choisir » : vous payez et vous vous garez maintenant. « Réserver » : la place vous est tenue pour plus tard.</p>
      </div>
    </section>
  );
}

/** Niveaux d'un parking, du plus haut au plus bas (0, -1, -2...). */
function niveauxDe(zones) {
  return [...new Set(zones.map((z) => z.niveau))].sort((a, b) => b - a);
}

/** Zone où le conducteur est garé, si son stationnement en cours est dans ce parking ; sinon null. */
function zoneDuStationnement(stationnement, parking, zones) {
  if (!stationnement || !parking || stationnement.statut !== "EN_COURS") return null;
  if (String(stationnement.parkingId) !== String(parking.id)) return null;
  return zones.find((z) => z.code === stationnement.zone && z.niveau === stationnement.niveau) ?? null;
}

/**
 * Habillage de l'écran. Les places reprennent le code du prototype d'Achveiya (vert = libre, rouge = occupée)
 * en teintes claires : ces règles ne s'appliquent qu'à l'intérieur de .choix-fond.
 */
const STYLES_CHOIX = `
  .choix-fond { min-height: 100dvh; background: ${theme.bg}; font-family: ${POLICE}; color: ${theme.ink}; }
  .choix-page { max-width: 1200px; margin: 0 auto; padding: 16px 16px 32px; box-sizing: border-box; }
  .choix-page--selection { padding-bottom: 176px; }

  .choix-ariane { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 8px; margin: 4px 0 14px; font-size: 13.5px; color: ${theme.muted}; }
  .choix-ariane a { color: ${theme.accent}; font-weight: 600; text-decoration: none; }
  .choix-ariane a:hover, .choix-lien:hover, .choix-message a:hover { text-decoration: underline; }

  .choix-entete { display: flex; flex-direction: column; gap: 12px; margin-bottom: 16px; }
  .choix-entete h1 { margin: 0; font-size: 22px; font-weight: 800; }

  /* Navigation entre parkings : Précédent / liste / Suivant */
  .choix-navigation { display: flex; align-items: center; gap: 8px; }
  .choix-navigation button, .choix-navigation select {
    min-height: 44px; border-radius: 10px; border: 1px solid ${theme.borderStrong};
    background: ${theme.surface}; color: ${theme.ink}; font: 700 13.5px ${POLICE};
  }
  .choix-navigation button { flex-shrink: 0; cursor: pointer; padding: 0 14px; transition: border-color 0.15s ease; }
  .choix-navigation select { flex: 1; min-width: 0; padding: 0 10px; }

  .choix-colonnes { display: flex; flex-direction: column; gap: 16px; }
  .choix-carte {
    padding: 16px; background: ${theme.surface}; border: 1px solid ${theme.border}; border-radius: 16px;
    box-shadow: 0 2px 8px rgba(18, 21, 28, 0.04);
  }
  .choix-carte h2 { margin: 0; font-size: 17px; font-weight: 700; }
  .choix-message { margin: 0; font-size: 14px; line-height: 1.5; color: ${theme.muted}; }
  .choix-message a, .choix-lien { color: ${theme.accent}; font-weight: 600; text-decoration: none; }

  /* Le plan */
  .choix-plan { display: flex; flex-direction: column; gap: 14px; }
  .choix-plan-tete { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px 16px; }
  .choix-plan-tete .fiche-zones { margin: 0; }
  .choix-compteur { font-size: 14px; color: ${theme.muted}; white-space: nowrap; }
  .choix-compteur strong { font-size: 17px; font-weight: 800; color: ${theme.successText}; }

  .choix-surface { padding: 14px; border-radius: 12px; background: ${theme.map}; overflow-x: auto; transition: opacity 0.2s ease; }
  .choix-acces {
    display: flex; align-items: center; gap: 12px; margin-bottom: 16px;
    font-size: 11.5px; font-weight: 700; letter-spacing: 0.06em; text-transform: uppercase;
  }
  .choix-acces b { font-size: 15px; }
  /* La route : un trait en pointillés entre l'entrée et la sortie */
  .choix-route { flex: 1; height: 0; border-top: 2px dashed ${theme.borderStrong}; }
  .choix-vide { margin: 24px 0; text-align: center; font-size: 14px; color: ${theme.muted}; }
  .choix-surface .fiche-plan { padding: 0; background: none; }

  /* Places : vert = libre, rouge = occupée ; la place choisie est d'un vert plus foncé. */
  .choix-surface .fiche-grille { grid-template-columns: repeat(var(--colonnes), minmax(48px, 1fr)); }
  .choix-surface .fiche-place { height: 58px; border-width: 1.5px; }
  .choix-surface .fiche-place--libre { background: ${theme.planLibreFond}; border-color: ${theme.planLibreBord}; color: ${theme.planLibreTexte}; }
  .choix-surface .fiche-place--occupee, .choix-surface .fiche-place--mienne {
    background: ${theme.planOccupeeFond}; border-color: ${theme.planOccupeeBord}; color: ${theme.planOccupeeTexte};
  }
  .choix-surface .fiche-place--active {
    background: ${theme.successText}; border-color: ${theme.successText}; color: #FFFFFF;
    box-shadow: 0 6px 14px rgba(22, 128, 61, 0.35);
  }
  /* Pas de voiture sur les places occupées : le numéro reste centré. */
  .choix-surface .fiche-place--occupee .fiche-place-icone { display: none; }
  .choix-surface .fiche-place--mienne .fiche-place-icone { color: ${theme.planOccupeeTexte}; }
  /* Pas d'allée dessinée entre les rangées : seulement un espace entre deux blocs de places. */
  .choix-surface .fiche-allee { height: 10px; background: none; }
  .choix-surface .fiche-allee::before, .choix-surface .fiche-allee span { display: none; }
  @media (hover: hover) {
    .choix-surface .fiche-place--libre:hover { border-color: ${theme.successText}; }
    .choix-navigation button:hover { border-color: ${theme.accent}; }
  }

  /* Colonne latérale : le parking en bref, ou la place choisie */
  .choix-resume, .choix-fiche { display: flex; flex-direction: column; gap: 16px; }
  .choix-surtitre { margin-bottom: 3px; font-size: 12px; font-weight: 700; letter-spacing: 0.06em; text-transform: uppercase; color: ${theme.accent}; }
  .choix-adresse { margin: 4px 0 0; font-size: 14px; color: ${theme.muted}; }
  .choix-chiffres { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; margin: 0; }
  .choix-chiffres div { padding: 12px 4px; border-radius: 10px; background: ${theme.stat}; text-align: center; }
  .choix-chiffres dd { margin: 0; font-size: 16px; font-weight: 700; }
  .choix-chiffres small { font-size: 12px; font-weight: 600; color: ${theme.muted}; }
  .choix-chiffres dt { margin-top: 2px; font-size: 11.5px; color: ${theme.muted}; }
  .choix-ma-place {
    display: flex; flex-wrap: wrap; justify-content: space-between; gap: 4px 12px; padding: 10px 12px; border-radius: 10px;
    background: ${theme.chip}; font-size: 13.5px;
  }
  .choix-ma-place a { color: ${theme.accent}; font-weight: 700; }
  .choix-invite { margin: 0; font-size: 14px; line-height: 1.5; color: ${theme.muted}; }
  .choix-lien { font-size: 14px; }

  .choix-fiche { animation: choix-apparition 0.18s ease-out; }
  @keyframes choix-apparition { from { opacity: 0.4; transform: translateY(4px); } to { opacity: 1; transform: none; } }
  .choix-fiche-tete { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
  .choix-numero { font-size: 28px; font-weight: 800; line-height: 1.1; }
  .choix-fermer {
    width: 40px; height: 40px; border-radius: 10px; flex-shrink: 0; cursor: pointer;
    border: 1px solid ${theme.border}; background: ${theme.surface}; color: ${theme.muted}; font-size: 15px;
  }
  .choix-badges { display: flex; flex-wrap: wrap; gap: 8px; }
  .choix-badges span {
    display: flex; align-items: center; gap: 5px; padding: 6px 10px; border-radius: 8px;
    background: ${theme.chip}; color: ${theme.muted}; font-size: 12.5px; font-weight: 700;
  }
  .choix-badges .choix-badge-libre { background: ${theme.planLibreFond}; color: ${theme.planLibreTexte}; }
  .choix-compat { display: flex; flex-direction: column; gap: 6px; padding: 12px 14px; border-radius: 12px; font-size: 13px; line-height: 1.4; }
  .choix-compat strong { display: flex; align-items: center; gap: 8px; font-size: 14px; font-weight: 700; }
  .choix-compat--oui { background: ${theme.planLibreFond}; color: ${theme.planLibreTexte}; }
  .choix-compat--non { background: ${theme.warningBg}; border: 1px solid ${theme.warningBorder}; color: ${theme.warningText}; }
  .choix-compat button {
    align-self: flex-start; margin-top: 4px; cursor: pointer; min-height: 40px; padding: 0 14px; border-radius: 10px;
    border: 1px solid ${theme.warningText}; background: ${theme.surface}; color: ${theme.warningText};
    font-family: inherit; font-size: 13.5px; font-weight: 700;
  }
  .choix-compat button:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .choix-barre-place em { font-style: normal; font-weight: 600; color: ${theme.warningText}; }
  .choix-tarif { display: flex; justify-content: space-between; align-items: baseline; padding-top: 14px; border-top: 1px solid ${theme.border}; font-size: 13.5px; color: ${theme.muted}; }
  .choix-tarif strong { font-size: 17px; font-weight: 800; color: ${theme.ink}; }
  .choix-tarif small { font-size: 13px; font-weight: 600; color: ${theme.muted}; }
  /* Sur téléphone, le bouton est dans la barre fixée en bas : il n'est pas répété dans la fiche. */
  .choix-fiche-action { display: none; }
  .choix-fiche-action p { margin: 10px 0 0; font-size: 12px; color: ${theme.muted}; text-align: center; }

  .choix-barre {
    position: fixed; left: 0; right: 0; bottom: 0; z-index: 5;
    padding: 12px 16px calc(14px + env(safe-area-inset-bottom, 0px));
    background: ${theme.surface}; border-top: 1px solid ${theme.border}; box-shadow: 0 -8px 24px rgba(18, 21, 28, 0.08);
  }
  .choix-barre > div { display: flex; align-items: center; gap: 16px; max-width: 608px; margin: 0 auto; }
  .choix-barre > div + div { margin-top: 10px; }
  .choix-barre > div:first-child { justify-content: space-between; }
  .choix-barre .fiche-bouton-reserver { flex-shrink: 0; padding: 10px 14px; font-size: 13.5px; border-radius: 10px; }
  .choix-fiche-action { flex-direction: column; gap: 10px; }
  .choix-barre-place { display: flex; flex-direction: column; min-width: 0; }
  .choix-barre-place strong { font-size: 15px; }
  .choix-barre-place span { font-size: 12.5px; color: ${theme.muted}; }
  .choix-barre .fiche-bouton-choisir { flex: 1; }

  .choix-navigation :focus-visible, .choix-fermer:focus-visible, .choix-ariane a:focus-visible, .choix-lien:focus-visible {
    outline: 3px solid ${theme.ink}; outline-offset: 2px; border-radius: 6px;
  }

  /* Écran étroit : les boutons de navigation ne gardent que leur flèche. */
  @media (max-width: 400px) {
    .choix-navigation button span { display: none; }
  }
  @media (min-width: 600px) {
    .choix-page { padding: 24px 24px 40px; }
    .choix-page--selection { padding-bottom: 184px; }
    .choix-carte { padding: 20px; }
    .choix-surface { padding: 20px; }
    .choix-surface .fiche-place { height: 68px; }
  }

  /* Ordinateur : titre et navigation sur une ligne, plan à gauche, fiche à droite avec son bouton. */
  @media (min-width: 900px) {
    .choix-page, .choix-page--selection { padding: 28px 32px 48px; }
    .choix-entete { flex-direction: row; align-items: center; justify-content: space-between; gap: 24px; margin-bottom: 20px; }
    .choix-entete h1 { font-size: 26px; }
    .choix-navigation { flex: 1; max-width: 520px; }
    .choix-colonnes { display: grid; grid-template-columns: minmax(0, 1fr) 380px; gap: 24px; align-items: start; }
    .choix-carte { padding: 24px; }
    .choix-lateral { position: sticky; top: 24px; }
    .choix-surface { padding: 24px; }
    .choix-surface .fiche-grille { gap: 12px; }
    .choix-surface .fiche-place { height: 76px; }
    .choix-surface .fiche-allee { height: 14px; }
    .choix-fiche-action { display: flex; }
    .choix-barre { display: none; }
  }
  @media (prefers-reduced-motion: reduce) {
    .choix-fiche { animation: none; }
  }

  // /* ADD: Style de la notification / Toast */
  // .choix-toast {
  //   display: flex;
  //   align-items: center;
  //   justify-content: space-between;
  //   padding: 12px 16px;
  //   margin-bottom: 16px;
  //   border-radius: 10px;
  //   font-size: 14px;
  //   font-weight: 600;
  //   animation: choix-apparition 0.2s ease-out;
  // }
  // .choix-toast--success {
  //   background: ${theme.planLibreFond};
  //   color: ${theme.planLibreTexte};
  //   border: 1px solid ${theme.planLibreBord};
  // }
  // .choix-toast--error {
  //   background: ${theme.warningBg};
  //   color: ${theme.warningText};
  //   border: 1px solid ${theme.warningBorder};
  // }
  // .choix-toast button {
  //   background: none;
  //   border: none;
  //   color: inherit;
  //   font-size: 16px;
  //   cursor: pointer;
  //   padding: 0 4px;
  // }
`;
