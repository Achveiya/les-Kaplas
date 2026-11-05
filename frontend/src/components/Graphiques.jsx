/**
 * Graphiques du tableau de bord analytique (Jira US13) : colonnes, courbe et barres horizontales, dessinés en SVG
 * sans bibliothèque (aucune dépendance à installer).
 *
 * Règles communes : traits fins (colonnes de 24 px au plus, arrondies en haut ; courbe de 2 px), grille discrète,
 * une seule valeur écrite sur le graphique (la plus importante), les autres au survol ou au clavier (Tab), et
 * toutes dans le tableau « Voir les données » sous chaque graphique. Les textes restent dans les couleurs de texte ;
 * seules les marques portent la couleur de la série.
 */
import React, { useLayoutEffect, useRef, useState } from "react";
import { theme } from "../theme";

/** Couleurs des séries (vérifiées : distinctes aussi pour les daltoniens, contraste >= 3:1 sur fond blanc). */
export const COULEURS = {
  occupation: theme.accent,
  occupationAttenuee: "#A9C5F1",
  infractions: "#C11574",
  infractionsAttenuee: "#EBA8CD",
};

const POLICE_AXE = 11.5;

/** Largeur disponible de l'élément, mise à jour quand la fenêtre change de taille. */
function useLargeur() {
  const ref = useRef(null);
  const [largeur, setLargeur] = useState(0);
  useLayoutEffect(() => {
    const element = ref.current;
    if (!element) return undefined;
    setLargeur(element.getBoundingClientRect().width);
    if (typeof ResizeObserver === "undefined") return undefined;
    const observateur = new ResizeObserver(([entree]) => setLargeur(entree.contentRect.width));
    observateur.observe(element);
    return () => observateur.disconnect();
  }, []);
  return [ref, largeur];
}

/** Échelle « ronde » de 0 à un maximum >= valeur, en 4 graduations au plus (plafonnée à 100 pour un pourcentage). */
export function echelle(valeurMax, pourcentage) {
  const max = Math.max(valeurMax, pourcentage ? 10 : 4);
  const brut = max / 4;
  const puissance = 10 ** Math.floor(Math.log10(brut));
  const pas = [1, 2, 2.5, 5, 10].map((m) => m * puissance).find((p) => p >= brut) ?? 10 * puissance;
  const pasArrondi = pourcentage ? pas : Math.max(1, Math.round(pas));
  let haut = Math.ceil(max / pasArrondi) * pasArrondi;
  if (pourcentage) haut = Math.min(100, haut);
  const graduations = [];
  for (let v = 0; v <= haut + 1e-9; v += pasArrondi) graduations.push(Math.round(v * 10) / 10);
  if (graduations[graduations.length - 1] !== haut) graduations.push(haut);
  return { haut, graduations };
}

/**
 * Une étiquette d'axe toutes les N colonnes, pour qu'elles ne se chevauchent jamais : N dépend de la plus longue
 * étiquette (environ 6,5 px par caractère à 11,5 px, plus 10 px d'air) et de la place disponible.
 */
function pasDesEtiquettes(donnees, largeurUtile) {
  const plusLongue = Math.max(1, ...donnees.map((d) => String(d.etiquette ?? "").length));
  const largeurEtiquette = plusLongue * 6.5 + 10;
  return Math.max(1, Math.ceil((donnees.length * largeurEtiquette) / Math.max(1, largeurUtile)));
}

const nombre = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 1 });

/** "41,7 %" ; "—" sans valeur. */
export function pourcent(valeur) {
  return valeur == null ? "—" : `${nombre.format(valeur)} %`;
}

/** Colonne arrondie en haut (4 px), carrée sur la ligne de base. */
function cheminColonne(x, y, largeur, hauteur) {
  const r = Math.min(4, largeur / 2, hauteur);
  return `M${x},${y + hauteur} V${y + r} Q${x},${y} ${x + r},${y} H${x + largeur - r} Q${x + largeur},${y} ${x + largeur},${y + r} V${y + hauteur} Z`;
}

function Infobulle({ visible, x, y, largeurConteneur, titre, valeur, couleur }) {
  if (!visible) return null;
  const gauche = Math.max(70, Math.min(largeurConteneur - 70, x));
  return (
    <div className="gra-bulle" style={{ left: gauche, top: y }} role="status">
      <strong>{valeur}</strong>
      <span>
        <i style={{ background: couleur }} aria-hidden="true" />
        {titre}
      </span>
    </div>
  );
}

/**
 * Colonnes : une par entrée de `donnees` ([{ cle, etiquette, titre, valeur }]), dans l'ordre. `cleMiseEnAvant` : la
 * colonne écrite en couleur pleine avec sa valeur (les autres sont atténuées) ; sans elle, toutes sont pleines.
 */
export function Colonnes({ donnees, couleur, couleurAttenuee, cleMiseEnAvant, pourcentage = true, formater, hauteur = 200, description }) {
  const [ref, largeur] = useLargeur();
  const [survol, setSurvol] = useState(null);
  const format = formater ?? (pourcentage ? pourcent : (v) => (v == null ? "—" : nombre.format(v)));
  const marges = { haut: 22, droite: 4, bas: 26, gauche: pourcentage ? 40 : 30 };
  const largeurUtile = Math.max(0, largeur - marges.gauche - marges.droite);
  const hauteurUtile = hauteur - marges.haut - marges.bas;
  const { haut, graduations } = echelle(Math.max(0, ...donnees.map((d) => d.valeur ?? 0)), pourcentage);
  const bande = donnees.length ? largeurUtile / donnees.length : 0;
  const epaisseur = Math.max(2, Math.min(24, bande - 2));
  const pasEtiquettes = pasDesEtiquettes(donnees, largeurUtile);
  const yDe = (v) => marges.haut + hauteurUtile - (v / haut) * hauteurUtile;

  return (
    <div className="gra-cadre" ref={ref}>
      {largeur > 0 && (
        <svg width={largeur} height={hauteur} role="img" aria-label={description}>
          {graduations.map((g) => (
            <g key={g}>
              <line x1={marges.gauche} x2={largeur - marges.droite} y1={yDe(g)} y2={yDe(g)} stroke={theme.border} strokeWidth="1" />
              <text x={marges.gauche - 6} y={yDe(g)} dy="0.32em" textAnchor="end" className="gra-axe">
                {pourcentage ? `${nombre.format(g)} %` : nombre.format(g)}
              </text>
            </g>
          ))}
          {donnees.map((d, i) => {
            const x = marges.gauche + i * bande + (bande - epaisseur) / 2;
            const valeur = d.valeur ?? 0;
            const h = (valeur / haut) * hauteurUtile;
            const enAvant = cleMiseEnAvant == null || d.cle === cleMiseEnAvant;
            const actif = survol === i;
            return (
              <g key={d.cle}>
                {h > 0 && (
                  <path
                    d={cheminColonne(x, yDe(valeur), epaisseur, h)}
                    fill={enAvant || actif ? couleur : couleurAttenuee ?? couleur}
                    opacity={actif && !enAvant ? 0.85 : 1}
                  />
                )}
                {cleMiseEnAvant != null && d.cle === cleMiseEnAvant && d.valeur != null && (
                  <text x={x + epaisseur / 2} y={yDe(valeur) - 6} textAnchor="middle" className="gra-valeur">
                    {format(d.valeur)}
                  </text>
                )}
                {i % pasEtiquettes === 0 && (
                  <text x={x + epaisseur / 2} y={hauteur - 8} textAnchor="middle" className="gra-axe">
                    {d.etiquette}
                  </text>
                )}
                {/* Zone de survol : toute la hauteur de la bande, plus large que la colonne. */}
                <rect
                  x={marges.gauche + i * bande}
                  y={marges.haut}
                  width={Math.max(bande, 1)}
                  height={hauteurUtile}
                  fill="transparent"
                  tabIndex={0}
                  aria-label={`${d.titre} : ${format(d.valeur)}`}
                  onPointerEnter={() => setSurvol(i)}
                  onPointerLeave={() => setSurvol(null)}
                  onFocus={() => setSurvol(i)}
                  onBlur={() => setSurvol(null)}
                  className="gra-cible"
                />
              </g>
            );
          })}
          <line x1={marges.gauche} x2={largeur - marges.droite} y1={yDe(0)} y2={yDe(0)} stroke={theme.borderStrong} strokeWidth="1" />
        </svg>
      )}
      {survol != null && donnees[survol] && (
        <Infobulle
          visible
          x={marges.gauche + survol * bande + bande / 2}
          y={yDe(donnees[survol].valeur ?? 0)}
          largeurConteneur={largeur}
          titre={donnees[survol].titre}
          valeur={format(donnees[survol].valeur)}
          couleur={couleur}
        />
      )}
    </div>
  );
}

/**
 * Courbe d'une série ([{ cle, etiquette, titre, valeur }]) avec un voile léger dessous. Le survol suit le pointeur
 * jusqu'au point le plus proche (ligne verticale + infobulle) ; la dernière valeur est écrite au bout de la courbe.
 * `clePartielle` : le point d'une période pas encore finie (aujourd'hui), relié en pointillés et dessiné creux.
 */
export function Courbe({ donnees, couleur, pourcentage = true, hauteur = 200, description, clePartielle }) {
  const [ref, largeur] = useLargeur();
  const [survol, setSurvol] = useState(null);
  const format = pourcentage ? pourcent : (v) => (v == null ? "—" : nombre.format(v));
  const marges = { haut: 22, droite: 46, bas: 26, gauche: pourcentage ? 40 : 30 };
  const largeurUtile = Math.max(0, largeur - marges.gauche - marges.droite);
  const hauteurUtile = hauteur - marges.haut - marges.bas;
  const { haut, graduations } = echelle(Math.max(0, ...donnees.map((d) => d.valeur ?? 0)), pourcentage);
  const xDe = (i) => marges.gauche + (donnees.length <= 1 ? largeurUtile / 2 : (i / (donnees.length - 1)) * largeurUtile);
  const yDe = (v) => marges.haut + hauteurUtile - (v / haut) * hauteurUtile;
  const indexPartiel = clePartielle == null ? -1 : donnees.findIndex((d) => d.cle === clePartielle);
  const points = donnees.map((d, i) => (d.valeur == null || i === indexPartiel ? null : [xDe(i), yDe(d.valeur)]));
  const segments = [];
  points.forEach((p, i) => {
    if (p == null) return;
    if (i === 0 || points[i - 1] == null) segments.push([p]);
    else segments[segments.length - 1].push(p);
  });
  const pasEtiquettes = pasDesEtiquettes(donnees, largeurUtile);
  const dernier = [...donnees.keys()].reverse().find((i) => donnees[i].valeur != null);

  function suivre(evenement) {
    const rect = evenement.currentTarget.getBoundingClientRect();
    const x = evenement.clientX - rect.left;
    if (donnees.length === 0) return;
    const i = donnees.length === 1 ? 0 : Math.round(((x - marges.gauche) / Math.max(1, largeurUtile)) * (donnees.length - 1));
    setSurvol(Math.max(0, Math.min(donnees.length - 1, i)));
  }

  function clavier(evenement) {
    if (evenement.key !== "ArrowRight" && evenement.key !== "ArrowLeft") return;
    evenement.preventDefault();
    const pas = evenement.key === "ArrowRight" ? 1 : -1;
    setSurvol((i) => Math.max(0, Math.min(donnees.length - 1, (i ?? (pas > 0 ? -1 : donnees.length)) + pas)));
  }

  return (
    <div className="gra-cadre" ref={ref}>
      {largeur > 0 && (
        <svg
          width={largeur}
          height={hauteur}
          role="img"
          aria-label={`${description} Flèches gauche et droite pour parcourir les jours.`}
          tabIndex={0}
          onPointerMove={suivre}
          onPointerLeave={() => setSurvol(null)}
          onKeyDown={clavier}
          onBlur={() => setSurvol(null)}
          className="gra-cible"
        >
          {graduations.map((g) => (
            <g key={g}>
              <line x1={marges.gauche} x2={largeur - marges.droite} y1={yDe(g)} y2={yDe(g)} stroke={theme.border} strokeWidth="1" />
              <text x={marges.gauche - 6} y={yDe(g)} dy="0.32em" textAnchor="end" className="gra-axe">
                {pourcentage ? `${nombre.format(g)} %` : nombre.format(g)}
              </text>
            </g>
          ))}
          {segments.map((seg, k) =>
            seg.length > 1 ? (
              <g key={k}>
                <path
                  d={`M${seg[0][0]},${yDe(0)} ${seg.map(([x, y]) => `L${x},${y}`).join(" ")} L${seg[seg.length - 1][0]},${yDe(0)} Z`}
                  fill={couleur}
                  opacity="0.1"
                />
                <path d={`M${seg.map(([x, y]) => `${x},${y}`).join(" L")}`} fill="none" stroke={couleur} strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
              </g>
            ) : (
              <circle key={k} cx={seg[0][0]} cy={seg[0][1]} r="4" fill={couleur} stroke={theme.surface} strokeWidth="2" />
            ),
          )}
          {indexPartiel >= 0 && donnees[indexPartiel].valeur != null && (
            <g>
              {indexPartiel > 0 && donnees[indexPartiel - 1].valeur != null && (
                <line
                  x1={xDe(indexPartiel - 1)}
                  y1={yDe(donnees[indexPartiel - 1].valeur)}
                  x2={xDe(indexPartiel)}
                  y2={yDe(donnees[indexPartiel].valeur)}
                  stroke={couleur}
                  strokeWidth="2"
                  strokeDasharray="3 4"
                  strokeLinecap="round"
                />
              )}
            </g>
          )}
          {donnees.map((d, i) =>
            i % pasEtiquettes === 0 ? (
              <text key={d.cle} x={xDe(i)} y={hauteur - 8} textAnchor="middle" className="gra-axe">
                {d.etiquette}
              </text>
            ) : null,
          )}
          <line x1={marges.gauche} x2={largeur - marges.droite} y1={yDe(0)} y2={yDe(0)} stroke={theme.borderStrong} strokeWidth="1" />
          {dernier != null && (
            <g>
              <circle
                cx={xDe(dernier)}
                cy={yDe(donnees[dernier].valeur)}
                r="4"
                fill={dernier === indexPartiel ? theme.surface : couleur}
                stroke={dernier === indexPartiel ? couleur : theme.surface}
                strokeWidth="2"
              />
              <text x={xDe(dernier) + 8} y={yDe(donnees[dernier].valeur)} dy="0.32em" className="gra-valeur">
                {format(donnees[dernier].valeur)}
              </text>
            </g>
          )}
          {survol != null && (
            <g pointerEvents="none">
              <line x1={xDe(survol)} x2={xDe(survol)} y1={marges.haut} y2={yDe(0)} stroke={theme.mutedLight} strokeWidth="1" />
              {donnees[survol].valeur != null && (
                <circle cx={xDe(survol)} cy={yDe(donnees[survol].valeur)} r="5" fill={couleur} stroke={theme.surface} strokeWidth="2" />
              )}
            </g>
          )}
        </svg>
      )}
      {survol != null && donnees[survol] && (
        <Infobulle
          visible
          x={xDe(survol)}
          y={yDe(donnees[survol].valeur ?? 0)}
          largeurConteneur={largeur}
          titre={donnees[survol].titre}
          valeur={format(donnees[survol].valeur)}
          couleur={couleur}
        />
      )}
    </div>
  );
}

/**
 * Barres horizontales : une ligne par entrée ([{ cle, libelle, detail, valeur, texteValeur }]), barre proportionnelle
 * à `valeur` sur `max` (le plus grand par défaut), valeur écrite au bout.
 */
export function Barres({ donnees, couleur, max, formater }) {
  const plafond = max ?? Math.max(1, ...donnees.map((d) => d.valeur ?? 0));
  return (
    <ul className="gra-barres">
      {donnees.map((d) => (
        <li key={d.cle}>
          <div className="gra-barres-libelle">
            <strong>{d.libelle}</strong>
            {d.detail && <span>{d.detail}</span>}
          </div>
          <div className="gra-barres-piste">
            <div
              className="gra-barres-barre"
              style={{ width: `${Math.max(0, Math.min(100, ((d.valeur ?? 0) / plafond) * 100))}%`, background: couleur }}
            />
            <span className="gra-barres-valeur">{formater ? formater(d.valeur) : d.valeur}</span>
          </div>
        </li>
      ))}
    </ul>
  );
}

/** Tableau repliable sous un graphique : toutes les valeurs, lisibles sans survol. */
export function DonneesDuGraphique({ colonnes, lignes }) {
  return (
    <details className="gra-donnees">
      <summary>Voir les données</summary>
      <div className="gra-donnees-defilement">
        <table>
          <thead>
            <tr>
              {colonnes.map((c) => (
                <th key={c} scope="col">
                  {c}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {lignes.map((ligne) => (
              <tr key={ligne[0]}>
                {ligne.map((cellule, i) => (i === 0 ? <th key={i} scope="row">{cellule}</th> : <td key={i}>{cellule}</td>))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </details>
  );
}

export const STYLES_GRAPHIQUES = `
  .gra-cadre { position: relative; width: 100%; min-width: 0; }
  .gra-cadre svg { display: block; overflow: visible; }
  .gra-axe { font-size: ${POLICE_AXE}px; fill: ${theme.muted}; font-variant-numeric: tabular-nums; }
  .gra-valeur { font-size: 12.5px; font-weight: 800; fill: ${theme.ink}; font-variant-numeric: tabular-nums; }
  .gra-cible { outline: none; cursor: crosshair; }
  .gra-cible:focus-visible { outline: 2px solid ${theme.ink}; outline-offset: 2px; }
  rect.gra-cible { cursor: default; }
  .gra-bulle {
    position: absolute; transform: translate(-50%, calc(-100% - 10px)); pointer-events: none; z-index: 2;
    display: flex; flex-direction: column; gap: 2px; padding: 8px 10px; border-radius: 10px; white-space: nowrap;
    background: ${theme.ink}; color: #FFFFFF; box-shadow: 0 4px 14px rgba(18, 21, 28, 0.18);
  }
  .gra-bulle strong { font-size: 14px; font-weight: 800; font-variant-numeric: tabular-nums; }
  .gra-bulle span { display: flex; align-items: center; gap: 6px; font-size: 12px; color: #D0D6DD; }
  .gra-bulle i { display: inline-block; width: 12px; height: 2px; border-radius: 1px; }

  .gra-barres { margin: 0; padding: 0; list-style: none; display: flex; flex-direction: column; gap: 12px; }
  .gra-barres li { display: grid; grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr); align-items: center; gap: 12px; }
  .gra-barres-libelle { min-width: 0; display: flex; flex-direction: column; gap: 1px; }
  .gra-barres-libelle strong { font-size: 13.5px; font-weight: 700; overflow-wrap: anywhere; }
  .gra-barres-libelle span { font-size: 12px; color: ${theme.muted}; }
  .gra-barres-piste { display: flex; align-items: center; gap: 8px; min-width: 0; }
  .gra-barres-barre { height: 12px; min-width: 2px; border-radius: 0 4px 4px 0; flex-shrink: 0; max-width: calc(100% - 56px); }
  .gra-barres-valeur { font-size: 13px; font-weight: 800; font-variant-numeric: tabular-nums; white-space: nowrap; }

  .gra-donnees summary {
    cursor: pointer; width: fit-content; font-size: 13px; font-weight: 700; color: ${theme.accent};
    padding: 6px 0; list-style-position: inside;
  }
  .gra-donnees summary:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; border-radius: 4px; }
  .gra-donnees-defilement { max-height: 260px; overflow: auto; margin-top: 6px; border: 1px solid ${theme.border}; border-radius: 10px; }
  .gra-donnees table { width: 100%; border-collapse: collapse; font-size: 13px; font-variant-numeric: tabular-nums; }
  .gra-donnees th, .gra-donnees td { padding: 7px 10px; text-align: right; border-bottom: 1px solid ${theme.border}; }
  .gra-donnees th:first-child { text-align: left; font-weight: 600; }
  .gra-donnees thead th { position: sticky; top: 0; background: ${theme.stat}; color: ${theme.muted}; font-weight: 700; }
  .gra-donnees tr:last-child th, .gra-donnees tr:last-child td { border-bottom: 0; }
`;
