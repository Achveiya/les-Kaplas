/**
 * Écran : Plan du parking
 * User Story : US1 (bouton "Voir la zone" de la carte) / US6 – Consulter le plan du parking
 * Responsable : Mélissa Tefit (plan et sélection d'une place) ; US6 : Daniel Murugarajah
 * Concept et design du plan : prototype d'Achveiya Appudurai (demo/plan-parking/). L'écran en reprend
 *           la navigation "Précédent / liste des parkings / Suivant", le plan sur fond sombre avec sa route
 *           et ses flèches d'entrée / sortie, les places vertes (libres) et rouges (occupées) cliquables,
 *           et le compteur "Places libres : x / y". Deux couleurs seulement, comme dans le prototype :
 *           la place sélectionnée est d'un vert plus foncé, et la place du conducteur porte l'étiquette "Vous".
 *
 * Maquette de référence : artboard "11. Plan du parking (US6)"
 *
 * Affiche, niveau par niveau, toutes les places du parking d'après les données réelles :
 * GET /api/parkings/{id} (nom, tarif), GET /api/parkings/{id}/zones (zones et niveaux) et
 * GET /api/zones/{id}/places (statut, type et position de chaque place sur le plan).
 * La place du stationnement en cours du conducteur (GET /api/stationnements/{id}) est mise
 * en évidence (étiquette "Vous"). Une place libre se choisit d'un clic, puis "Choisir cette place"
 * mène au paiement (US2), comme sur l'écran de sélection d'une place (FichePlace.jsx).
 *
 * Mise en page : le plan occupe tout l'écran, sur fond sombre, comme la fenêtre du prototype.
 * La fiche de la place choisie est un panneau à droite sur ordinateur, et une feuille qui
 * remonte du bas de l'écran sur téléphone / tablette.
 *
 * Le parking affiché est lu dans l'URL : /plan-parking?parkingId=1
 */
import React, { useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { fetchParking, fetchParkings, fetchPlaces, fetchStationnement, fetchZones } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import {
  BoutonChoisir,
  disposerPlaces,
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
import { theme } from "../theme";

/**
 * Espace laissé entre deux blocs de rangées (sans allée dessinée, comme dans le prototype) et marge
 * autour des places sur le plan (px) : les mêmes valeurs que dans STYLES_PLAN.
 */
const HAUTEUR_ALLEE = 14;
const MARGE_PLACES = 16;
/** Bornes de la taille d'une case : assez grande pour le doigt, jamais démesurée sur un grand écran. */
const CASE_MIN = { largeur: 48, hauteur: 44 };
const CASE_MAX = { largeur: 420, hauteur: 300 };
/**
 * Part de l'espace calculé réellement donnée aux cases, pour laisser un peu d'air autour de la grille.
 * Sur téléphone la grille n'est pas réduite : elle occupe déjà tout juste 90 % de l'espace.
 */
const RESPIRATION = 0.96;

export default function PlanParking() {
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
  const [loading, setLoading] = useState(true);
  const [erreur, setErreur] = useState(null);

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

  // 3. Taille des cases : elles grandissent pour remplir l'espace laissé par la route et le compteur,
  //    qu'il y ait 6 places ou 50. Recalculé quand le plan ou la taille de l'écran change.
  const surfaceRef = useRef(null);
  const [tailleCase, setTailleCase] = useState(null);
  const grille = useMemo(() => dimensionsGrille(plan), [plan]);
  useLayoutEffect(() => {
    const surface = surfaceRef.current;
    if (!surface) return;
    const calculer = () => {
      const occupe = [".plan-acces", ".plan-pied"].reduce((total, bloc) => total + (surface.querySelector(bloc)?.offsetHeight ?? 0), 0);
      setTailleCase(
        calculerTailleCase(surface.clientWidth - 2 * MARGE_PLACES, surface.clientHeight - occupe - 2 * MARGE_PLACES, grille)
      );
    };
    calculer();
    const observateur = new ResizeObserver(calculer);
    observateur.observe(surface);
    return () => observateur.disconnect();
  }, [grille, parking, stationnement]);

  const niveaux = useMemo(() => niveauxDe(zones), [zones]);
  const toutesLesPlaces = plan.flatMap((p) => p.places);
  const nbLibres = toutesLesPlaces.filter((p) => p.statut === "LIBRE").length;
  const premierChargement = loading && plan.length === 0;

  // "Votre place" : la place du stationnement en cours, retrouvée par sa zone et son numéro.
  const maZone = zoneDuStationnement(stationnement, parking, zones);
  const maPlace = plan.find((p) => p.zone.id === maZone?.id)?.places.find((p) => p.numero === stationnement?.place) ?? null;

  const selection = plan.flatMap((p) => p.places.map((place) => ({ place, zone: p.zone }))).find((s) => s.place.id === placeId) ?? null;

  function ouvrirParking(id) {
    setParametres({ parkingId: id }, { replace: true });
  }

  return (
    <div className="plan-ecran">
      <style>{STYLES_FICHE + STYLES_PLAN}</style>

      <div className="plan-barre">
        <header className="plan-entete">
          <Link to="/" aria-label="Retour à la carte" className="plan-retour">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <polyline points="15 18 9 12 15 6" />
            </svg>
          </Link>
          <div style={{ minWidth: 0 }}>
            <h1>Plan du parking</h1>
            <nav aria-label="Fil d'Ariane" className="plan-ariane">
              <span>{parking?.nom ?? (parkingId ? "Chargement..." : "Aucun parking choisi")}</span>
              {niveau != null && (
                <>
                  <span aria-hidden="true">›</span>
                  <strong>Niveau {niveau}</strong>
                </>
              )}
            </nav>
          </div>
        </header>
        <NavigationParkings parkings={parkings} parkingId={parkingId} onChoisir={ouvrirParking} />
      </div>

      <BandeauDemo style={{ margin: "10px 12px 0" }} />

      {niveaux.length > 1 && (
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
      )}

      <div className="plan-corps">
        {/* Plan du niveau */}
        <main ref={surfaceRef} className="plan-surface" aria-busy={loading}>
          <AccesPlan />

          <div
            className="plan-places"
            style={{
              opacity: loading && !premierChargement ? 0.55 : 1,
              "--case-largeur": `${tailleCase?.largeur ?? CASE_MIN.largeur}px`,
              "--case-hauteur": `${tailleCase?.hauteur ?? CASE_MIN.hauteur}px`,
              "--case-ecart": `${tailleCase?.ecart ?? 8}px`,
              "--case-police": `${tailleCase?.police ?? 12.5}px`,
            }}
          >
            {!parkingId ? (
              <p className="plan-message">
                Choisissez un parking sur la carte pour afficher son plan. <Link to="/">Retour à la carte</Link>
              </p>
            ) : erreur ? (
              <p className="plan-message" role="alert">
                {erreur} <Link to="/">Retour à la carte</Link>
              </p>
            ) : premierChargement ? (
              <PlanSquelette />
            ) : toutesLesPlaces.length === 0 ? (
              <p className="plan-message">Ce niveau n'a pas encore de place.</p>
            ) : (
              plan.map(({ zone, places }) => (
                <React.Fragment key={zone.id}>
                  {plan.length > 1 && <div className="fiche-zone-titre">Zone {zone.code}</div>}
                  <PlanZone
                    places={places}
                    placeId={placeId}
                    maPlaceId={maPlace?.id}
                    zone={zone}
                    onChoisir={setPlaceId}
                    sansCadre
                  />
                </React.Fragment>
              ))
            )}
          </div>

          {parking && !erreur && (
            <div className="plan-pied">
              <div className="plan-compteur" role="status">
                <div>
                  {parking.nom}
                  {niveau != null && ` · Niveau ${niveau}`}
                </div>
                {!premierChargement && (
                  <div>
                    Places libres : {nbLibres} / {toutesLesPlaces.length}
                  </div>
                )}
              </div>

            </div>
          )}
        </main>

        {/* Fiche de la place choisie : panneau à droite (ordinateur) ou feuille en bas (téléphone / tablette) */}
        {selection ? (
          <PanneauPlace
            place={selection.place}
            zone={selection.zone}
            tarifHoraire={parking?.tarifHoraire}
            onFermer={() => setPlaceId(null)}
          />
        ) : (
          parking &&
          !erreur && (
            <ResumeParking
              parking={parking}
              niveaux={niveaux}
              nbLibresNiveau={premierChargement ? null : nbLibres}
              maPlace={maZone ? { numero: stationnement.place, niveau: maZone.niveau, stationnementId: stationnement.id } : null}
            />
          )
        )}
      </div>
    </div>
  );
}

/** Panneau affiché tant qu'aucune place n'est choisie : le parking en bref, et comment choisir une place. */
function ResumeParking({ parking, niveaux, nbLibresNiveau, maPlace }) {
  return (
    <aside className="plan-panneau plan-panneau--resume">
      <div>
        <div className="plan-panneau-libelle">Parking</div>
        <div className="plan-panneau-titre">{parking.nom}</div>
        <div className="plan-adresse">{parking.adresse}</div>
      </div>

      <dl className="plan-chiffres">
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
        <div className="plan-ma-place">
          <span>
            Votre place : <strong>{maPlace.numero}</strong> · Niveau {maPlace.niveau}
          </span>
          <Link to={`/stationnement-actif?stationnementId=${maPlace.stationnementId}`}>Voir mon stationnement</Link>
        </div>
      )}

      <div className="plan-invite" role="status">
        {nbLibresNiveau === 0
          ? niveaux.length > 1
            ? "Aucune place libre à ce niveau : changez de niveau ou de parking."
            : "Aucune place libre : passez à un autre parking avec Précédent / Suivant."
          : "Choisissez une place libre sur le plan pour voir ses détails et la réserver."}
      </div>
    </aside>
  );
}

/** Fiche de la place choisie, sur fond sombre : type, dimensions, tarif et bouton vers le paiement. */
function PanneauPlace({ place, zone, tarifHoraire, onFermer }) {
  return (
    // La clé relance l'animation d'apparition à chaque changement de place.
    <aside key={place.id} className="plan-panneau plan-panneau--place" aria-live="polite">
      <div className="plan-panneau-tete">
        <div>
          <div className="plan-panneau-libelle">Place sélectionnée</div>
          <div className="plan-panneau-numero">{place.numero}</div>
        </div>
        <button onClick={onFermer} aria-label="Fermer la fiche de la place" className="plan-fermer">
          ✕
        </button>
      </div>

      <div className="plan-badges">
        <span>
          {place.type === "PMR" && <PmrIcon />}
          {place.type === "ELECTRIQUE" && <EclairIcon />}
          {formatType(place.type)}
        </span>
        <span>
          Zone {zone.code} · Niveau {zone.niveau}
        </span>
        <span className="plan-badge-libre">Libre</span>
      </div>

      <dl className="plan-mesures">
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

      <div className="plan-action">
        {tarifHoraire != null && (
          <div className="plan-tarif">
            <span>Tarif</span>
            <strong>{formatTarif(tarifHoraire)} / h</strong>
          </div>
        )}
        <BoutonChoisir place={place} />
      </div>
    </aside>
  );
}

/** Barre du prototype : "◄ Précédent", liste des parkings, "Suivant ►". */
function NavigationParkings({ parkings, parkingId, onChoisir }) {
  const index = parkings.findIndex((pk) => String(pk.id) === String(parkingId));
  if (index === -1 || parkings.length < 2) return null;
  const voisin = (pas) => parkings[(index + pas + parkings.length) % parkings.length].id;

  return (
    <nav className="plan-navigation" aria-label="Changer de parking">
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
    <div className="plan-acces" aria-hidden="true">
      <div className="plan-route" />
      <div className="plan-fleches">
        <span style={{ color: theme.planEntree }}>
          <b>⬇</b> Entrée
        </span>
        <span style={{ color: theme.planSortie }}>
          Sortie <b>⬆</b>
        </span>
      </div>
    </div>
  );
}

/**
 * Habillage repris du prototype d'Achveiya : écran sombre, barre de navigation, route en pointillés,
 * places vertes / rouges à bord blanc. Ces règles ne s'appliquent qu'à l'intérieur de .plan-ecran.
 */
const STYLES_PLAN = `
  .plan-ecran {
    height: 100dvh; display: flex; flex-direction: column; overflow: hidden;
    background: ${theme.planFond}; color: #FFFFFF; font-family: ${POLICE};
  }
  .plan-ecran a { color: #FFFFFF; }

  /* Barre du haut : retour, titre, puis la navigation entre parkings du prototype. */
  .plan-barre { display: flex; flex-direction: column; gap: 10px; padding: 12px; background: ${theme.planRoute}; }
  .plan-entete { display: flex; align-items: center; gap: 12px; min-width: 0; }
  .plan-entete h1 { margin: 0; font-size: 16.5px; font-weight: 800; }
  .plan-retour {
    width: 44px; height: 44px; border-radius: 10px; flex-shrink: 0;
    display: flex; align-items: center; justify-content: center; background: ${theme.planBouton};
    transition: background 0.15s ease;
  }
  .plan-retour:hover, .plan-navigation button:hover, .plan-fermer:hover { background: #5A5A5A; }
  .plan-ariane { display: flex; align-items: center; gap: 6px; margin-top: 2px; font-size: 12px; color: #C9CDD2; white-space: nowrap; }
  .plan-ariane span:first-child { min-width: 0; overflow: hidden; text-overflow: ellipsis; }
  .plan-ariane strong { color: #FFFFFF; }

  .plan-navigation { display: flex; align-items: center; gap: 8px; }
  .plan-navigation button, .plan-navigation select { min-height: 44px; border-radius: 8px; border: none; font: 700 13px ${POLICE}; }
  .plan-navigation button {
    flex-shrink: 0; cursor: pointer; padding: 0 14px; background: ${theme.planBouton}; color: #FFFFFF;
    transition: background 0.15s ease;
  }
  .plan-navigation select { flex: 1; min-width: 0; padding: 0 8px; background: #FFFFFF; color: ${theme.ink}; }

  .plan-ecran .fiche-zones { margin: 0; padding: 10px 12px 0; flex-shrink: 0; }
  /* Onglets de niveau sans couleur : clair = niveau affiché. */
  .plan-ecran .fiche-zone { border-color: transparent; border-radius: 8px; background: ${theme.planBouton}; color: #FFFFFF; font-size: 12.5px; }
  .plan-ecran .fiche-zone .fiche-zone-compteur { border-radius: 6px; background: rgba(255, 255, 255, 0.14); color: #FFFFFF; font-size: 11.5px; }
  .plan-ecran .fiche-zone[aria-pressed="true"] { background: #FFFFFF; color: ${theme.ink}; }
  .plan-ecran .fiche-zone[aria-pressed="true"] .fiche-zone-compteur { background: ${theme.chip}; color: ${theme.muted}; }
  .plan-ecran .fiche-bouton-choisir { background: ${theme.planLibre}; border-radius: 8px; font-size: 14.5px; }

  /* Corps : le plan prend toute la place restante ; lui seul défile si l'écran est trop petit. */
  .plan-corps { flex: 1; min-height: 0; display: flex; position: relative; }
  .plan-surface { flex: 1; min-width: 0; overflow: auto; display: flex; flex-direction: column; }
  .plan-acces { flex-shrink: 0; padding-top: 10px; }
  .plan-route { height: 30px; background: ${theme.planRoute}; position: relative; }
  .plan-route::before { content: ""; position: absolute; left: 0; right: 0; top: 50%; border-top: 2px dashed #FFFFFF; }
  .plan-fleches {
    display: flex; justify-content: space-between; padding: 8px 24px 0;
    font-size: 12.5px; font-weight: 700; letter-spacing: 0.06em; text-transform: uppercase;
  }
  .plan-fleches span { display: flex; align-items: center; gap: 0.4em; }
  .plan-fleches b { font-size: 1.9em; line-height: 1; }

  /* Les places sont centrées dans l'espace laissé libre entre la route et le compteur. */
  .plan-places { flex-shrink: 0; margin: auto 0; padding: ${MARGE_PLACES}px; overflow-x: auto; transition: opacity 0.2s ease; }
  /* La taille des cases est calculée d'après l'espace disponible (voir calculerTailleCase). */
  .plan-ecran .fiche-grille { gap: var(--case-ecart); grid-template-columns: repeat(var(--colonnes), var(--case-largeur)); }
  .plan-ecran .fiche-place { height: var(--case-hauteur); font-size: var(--case-police); gap: 3px; }
  .plan-ecran .fiche-place-numero { font-size: var(--case-police); }
  .plan-ecran .fiche-place .fiche-place-icone, .plan-ecran .fiche-place .fiche-place-icone svg { height: calc(var(--case-police) * 1.15); width: auto; }
  /* Les cases sans icône gardent la place de l'icône : tous les numéros sont alignés sur la même ligne. */
  .plan-ecran .fiche-place .fiche-place-icone:empty { display: flex; }
  /* Pas d'allée dessinée entre les rangées : seulement un espace entre deux blocs de places. */
  .plan-ecran .fiche-allee { height: ${HAUTEUR_ALLEE}px; background: none; }
  .plan-ecran .fiche-allee::before, .plan-ecran .fiche-allee span { display: none; }
  .plan-places .fiche-plan { padding: 0; background: none; }
  .plan-places .fiche-zone-titre { color: #FFFFFF; text-align: center; }
  .plan-message { margin: 0; text-align: center; font-size: 13.5px; line-height: 1.5; }

  .plan-ecran .fiche-place { border-color: #FFFFFF; border-radius: 6px; color: #FFFFFF; }
  .plan-ecran .fiche-place--libre { background: ${theme.planLibre}; }
  .plan-ecran .fiche-place--occupee { background: ${theme.planOccupee}; }
  /* Rouge ou vert, c'est tout : la place du conducteur est une place occupée, repérée par l'étiquette "Vous". */
  .plan-ecran .fiche-place--mienne { background: ${theme.planOccupee}; }
  .plan-ecran .fiche-place--active {
    background: ${theme.planSelection}; box-shadow: 0 0 0 3px ${theme.planFond}, 0 0 0 6px #FFFFFF; transform: none;
  }
  /* Pas de voiture sur les places occupées ; l'emplacement de l'icône est gardé pour aligner les numéros. */
  .plan-ecran .fiche-place:disabled .fiche-place-icone svg { visibility: hidden; }
  .plan-ecran .fiche-place .fiche-place-icone { color: rgba(255, 255, 255, 0.7); }
  .plan-ecran .fiche-place--libre .fiche-place-icone, .plan-ecran .fiche-place--active .fiche-place-icone { color: #FFFFFF; }
  .plan-ecran .fiche-place:focus-visible, .plan-ecran .fiche-zone:focus-visible, .plan-ecran .fiche-bouton-choisir:focus-visible,
  .plan-navigation :focus-visible, .plan-retour:focus-visible, .plan-fermer:focus-visible {
    outline: 3px solid #FFFFFF; outline-offset: 2px;
  }
  @media (hover: hover) {
    .plan-ecran .fiche-place--libre:hover { border-color: #FFFFFF; filter: brightness(1.15); box-shadow: 0 6px 14px rgba(0, 0, 0, 0.4); }
  }
  .plan-ecran .fiche-squelette { background: #555555; border-color: #777777; }

  .plan-pied { flex-shrink: 0; display: flex; flex-direction: column; align-items: center; gap: 10px; padding: 0 12px 16px; }
  .plan-compteur { text-align: center; font-size: 14.5px; font-weight: 700; line-height: 1.45; }

  /*
   * Panneau du bas (téléphone / tablette) : le parking en bref, puis la fiche de la place choisie.
   * Sa hauteur est la même dans les deux cas, pour que le plan ne bouge pas quand on choisit une place.
   */
  .plan-corps { flex-direction: column; }
  .plan-panneau {
    flex-shrink: 0; box-sizing: border-box; height: 232px; overflow-y: auto; background: ${theme.planRoute};
    display: flex; flex-direction: column; gap: 10px;
    padding: 14px 16px calc(14px + env(safe-area-inset-bottom, 0px));
    border-radius: 18px 18px 0 0; box-shadow: 0 -10px 30px rgba(0, 0, 0, 0.45);
  }
  .plan-panneau--place { animation: plan-feuille 0.2s ease-out; }
  @keyframes plan-feuille { from { transform: translateY(24px); opacity: 0.4; } to { transform: none; opacity: 1; } }

  .plan-adresse { display: none; margin-top: 2px; color: #C9CDD2; }
  .plan-chiffres { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; margin: 0; }
  .plan-chiffres div { padding: 8px 4px; border-radius: 10px; background: ${theme.planFond}; text-align: center; }
  .plan-chiffres dd { margin: 0; font-size: 15.5px; font-weight: 800; }
  .plan-chiffres small { font-size: 11.5px; font-weight: 600; color: #C9CDD2; }
  .plan-chiffres dt { font-size: 11px; color: #C9CDD2; }
  .plan-ma-place {
    display: flex; flex-wrap: wrap; justify-content: space-between; gap: 4px 12px; padding: 9px 12px; border-radius: 10px;
    background: ${theme.planBouton}; font-size: 12.5px;
  }
  .plan-ma-place a { font-weight: 700; }
  .plan-invite { display: flex; align-items: center; gap: 10px; margin-top: auto; font-size: 12.5px; line-height: 1.4; color: #D5D9DE; }
  .plan-panneau-tete { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
  .plan-panneau-libelle { font-size: 11.5px; font-weight: 700; color: #C9CDD2; }
  .plan-panneau-numero { font-size: 23px; font-weight: 800; line-height: 1.1; }
  .plan-panneau-titre { font-size: 15.5px; font-weight: 700; }
  .plan-fermer {
    width: 40px; height: 40px; border-radius: 10px; border: none; cursor: pointer; flex-shrink: 0;
    background: ${theme.planBouton}; color: #FFFFFF; font-size: 14.5px; transition: background 0.15s ease;
  }
  .plan-badges { display: flex; flex-wrap: wrap; gap: 6px; }
  .plan-badges span {
    display: flex; align-items: center; gap: 5px; padding: 5px 10px; border-radius: 8px;
    background: ${theme.planBouton}; font-size: 12px; font-weight: 700;
  }
  .plan-badges .plan-badge-libre { background: ${theme.planLibre}; }
  /* Sur la feuille, les dimensions tiennent sur une ligne pour laisser voir le plan. */
  .plan-mesures { display: flex; gap: 14px; margin: 0; font-size: 12px; color: #C9CDD2; }
  .plan-mesures div { display: flex; flex-direction: row-reverse; gap: 5px; }
  .plan-mesures dd { margin: 0; font-weight: 700; color: #FFFFFF; }
  .plan-action { display: flex; align-items: center; gap: 14px; }
  .plan-action .fiche-bouton-choisir { flex: 1; padding: 14px; }
  .plan-tarif { display: flex; flex-direction: column; font-size: 11.5px; color: #C9CDD2; white-space: nowrap; }
  .plan-tarif strong { font-size: 14.5px; color: #FFFFFF; }

  /* Écran étroit : les boutons de navigation ne gardent que leur flèche. */
  @media (max-width: 400px) {
    .plan-navigation button span { display: none; }
  }
  @media (min-width: 600px) {
    .plan-route { height: 36px; }
    .plan-compteur { font-size: 16.5px; }
    .plan-panneau { padding-left: max(24px, calc((100% - 640px) / 2)); padding-right: max(24px, calc((100% - 640px) / 2)); }
  }

  /*
   * Ordinateur : titre et navigation sur une ligne, panneau à droite du plan sur toute la hauteur.
   * Toutes les tailles sont en "em" : elles suivent la taille de texte de l'écran, qui grandit avec la
   * largeur de la fenêtre, pour que la barre, les flèches et le panneau restent lisibles sur un grand écran.
   */
  @media (min-width: 900px) {
    .plan-ecran { font-size: clamp(15.5px, 1.1vw, 29px); }
    .plan-barre { flex-direction: row; align-items: center; justify-content: space-between; gap: 1.5em; padding: 0.9em 1.5em; }
    .plan-entete { gap: 1em; }
    .plan-entete h1 { font-size: 1.4em; }
    .plan-ariane { font-size: 0.95em; margin-top: 0.15em; }
    .plan-retour { width: 3.2em; height: 3.2em; }
    .plan-retour svg { width: 1.3em; height: 1.3em; }
    .plan-navigation { flex: 1; max-width: 42em; gap: 0.6em; }
    .plan-navigation button, .plan-navigation select { min-height: 3.2em; font-size: 1em; }
    .plan-navigation button { padding: 0 1.2em; }
    .plan-navigation select { padding: 0 0.8em; }

    .plan-ecran .fiche-zones { padding: 1em 1.5em 0; gap: 0.6em; }
    .plan-ecran .fiche-zone { min-height: 3em; padding: 0 0.7em 0 1.2em; font-size: 1em; gap: 0.6em; }
    .plan-ecran .fiche-zone-compteur { font-size: 0.85em; padding: 0.3em 0.75em; }

    .plan-acces { padding-top: 1em; }
    .plan-route { height: 3em; }
    .plan-route::before { border-top-width: 3px; }
    .plan-fleches { padding: 0.9em 2em 0; font-size: 1.05em; }
    .plan-fleches b { font-size: 2.2em; }
    .plan-pied { padding: 0 1.5em 1.4em; }
    .plan-compteur { font-size: 1.3em; }
    .plan-message { font-size: 1.1em; }

    .plan-corps { flex-direction: row; }
    .plan-panneau {
      width: 24em; height: auto; gap: 1.4em; padding: 1.8em 1.5em;
      border-radius: 0; box-shadow: none; border-left: 1px solid #000000; overflow-y: auto; animation: none;
    }
    .plan-panneau-libelle { font-size: 0.8em; letter-spacing: 0.06em; text-transform: uppercase; }
    .plan-panneau-titre { font-size: 1.5em; line-height: 1.25; }
    .plan-panneau-numero { font-size: 2.6em; }
    .plan-adresse { display: block; margin-top: 0.3em; font-size: 0.95em; }
    .plan-chiffres { gap: 0.6em; }
    .plan-chiffres div { padding: 1em 0.3em; }
    .plan-chiffres dd { font-size: 1.5em; }
    .plan-chiffres small { font-size: 0.6em; }
    .plan-chiffres dt { font-size: 0.8em; margin-top: 0.2em; }
    .plan-ma-place { flex-direction: column; gap: 0.3em; padding: 0.9em 1em; font-size: 0.95em; }
    .plan-invite { margin-top: auto; gap: 0.8em; padding: 1em; border-radius: 8px; background: ${theme.planFond}; font-size: 0.95em; line-height: 1.45; }
    .plan-fermer { width: 2.8em; height: 2.8em; font-size: 1em; }
    .plan-badges { gap: 0.5em; }
    .plan-badges span { padding: 0.4em 0.8em; font-size: 0.9em; }
    .plan-badges svg { width: 1em; height: 1em; }
    .plan-mesures { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 0.6em; font-size: 0.8em; }
    .plan-mesures div { flex-direction: column; align-items: center; gap: 0.2em; padding: 1em 0.3em; border-radius: 8px; background: ${theme.planFond}; }
    .plan-mesures dd { font-size: 1.5em; }
    .plan-action { flex-direction: column; align-items: stretch; gap: 1em; margin-top: auto; }
    .plan-tarif { flex-direction: row; justify-content: space-between; align-items: baseline; font-size: 0.95em; padding-top: 1em; border-top: 1px solid ${theme.planBouton}; }
    .plan-tarif strong { font-size: 1.4em; }
    .plan-ecran .fiche-bouton-choisir { padding: 1em; font-size: 1.05em; }
  }
  @media (prefers-reduced-motion: reduce) {
    .plan-panneau--place { animation: none; }
  }
`;

/** Nombre de colonnes, de rangées, d'allées et de titres de zone du plan affiché (toutes zones du niveau). */
function dimensionsGrille(plan) {
  if (plan.length === 0) return { colonnes: 5, rangees: 2, allees: 1, titres: 0 };
  const zones = plan.map(({ places }) => disposerPlaces(places));
  return {
    colonnes: Math.max(1, ...zones.map((z) => z.colonnes)),
    rangees: Math.max(1, zones.reduce((total, z) => total + z.rangees, 0)),
    // Une allée après une rangée sur deux, comme dans PlanZone.
    allees: zones.reduce((total, z) => total + Math.ceil(z.rangees / 2), 0),
    titres: plan.length > 1 ? plan.length : 0,
  };
}

/**
 * Taille d'une case pour que la grille remplisse au mieux l'espace disponible, en gardant
 * des proportions de place de parking et des bornes raisonnables.
 */
function calculerTailleCase(largeurDispo, hauteurDispo, { colonnes, rangees, allees, titres }) {
  const borner = (valeur, min, max) => Math.min(max, Math.max(min, valeur));
  const ecart = largeurDispo < 480 ? 8 : 14;
  const lignes = rangees + allees;
  const hauteurFixe = allees * HAUTEUR_ALLEE + (lignes - 1) * ecart + titres * 34;

  let largeur = borner((largeurDispo - (colonnes - 1) * ecart) / colonnes, CASE_MIN.largeur, CASE_MAX.largeur);
  let hauteur = borner((hauteurDispo - hauteurFixe) / rangees, CASE_MIN.hauteur, CASE_MAX.hauteur);
  // Sur un écran étroit les cases sont peu larges : elles peuvent alors être un peu plus hautes que larges.
  hauteur = Math.max(CASE_MIN.hauteur, Math.min(hauteur, largeur * 1.3));
  largeur = Math.max(CASE_MIN.largeur, Math.min(largeur, hauteur * 1.9));

  const reduction = largeurDispo < 480 ? 1 : RESPIRATION;
  largeur = Math.max(CASE_MIN.largeur, largeur * reduction);
  hauteur = Math.max(CASE_MIN.hauteur, hauteur * reduction);

  return {
    largeur: Math.floor(largeur),
    hauteur: Math.floor(hauteur),
    ecart,
    police: Math.round(borner(hauteur * 0.19, 12.5, 38) * 2) / 2,
  };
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
