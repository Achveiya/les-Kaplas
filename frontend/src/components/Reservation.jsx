import React, { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { STATUTS_RESERVATION, expirationsASignaler, libelleStatut, marquerExpirationsVues, notifierExpiration } from "../reservations";
import { theme } from "../theme";
import { formatHeure } from "./Stationnement";

/**
 * Éléments communs aux écrans de réservation (US5) : formats de date, pastille de statut et styles.
 */

const formatJourFr = new Intl.DateTimeFormat("fr-FR", { weekday: "long", day: "numeric", month: "long" });
const formatDateCourteFr = new Intl.DateTimeFormat("fr-FR", { day: "2-digit", month: "2-digit", year: "numeric" });

function memeJour(a, b) {
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
}

/** "aujourd'hui", "demain", "hier" ou "mardi 13 octobre", par rapport à `reference` (maintenant par défaut). */
export function formatJour(date, reference = Date.now()) {
  const jour = new Date(date);
  const base = new Date(reference);
  const decale = (n) => new Date(base.getFullYear(), base.getMonth(), base.getDate() + n);
  if (memeJour(jour, base)) return "aujourd'hui";
  if (memeJour(jour, decale(1))) return "demain";
  if (memeJour(jour, decale(-1))) return "hier";
  return formatJourFr.format(jour);
}

/** "aujourd'hui à 18:45", "demain à 08:00", "mardi 13 octobre à 09:00" */
export function formatJourHeure(date, reference = Date.now()) {
  return `${formatJour(date, reference)} à ${formatHeure(date)}`;
}

/** "13/10/2026 à 18:45", pour les listes. */
export function formatDateHeure(date) {
  return `${formatDateCourteFr.format(new Date(date))} à ${formatHeure(date)}`;
}

/** Temps restant, en clair : "45 min", "1 h 05", "moins d'une minute". */
export function formatReste(millisecondes) {
  const minutes = Math.floor(millisecondes / 60_000);
  if (minutes < 1) return "moins d'une minute";
  if (minutes < 60) return `${minutes} min`;
  return `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
}

/** Pastille du statut d'une réservation : "En cours", "Utilisée", "Annulée", "Expirée". */
/** Pastille de statut ; avec `debut`, une réservation confirmée pas encore commencée s'affiche « À venir ». */
export function StatutReservation({ statut, debut }) {
  const texte = debut ? libelleStatut({ statut, debut }) : STATUTS_RESERVATION[statut] ?? statut;
  const avenir = texte === "À venir";
  return <span className={`res-statut res-statut--${avenir ? "avenir" : statut.toLowerCase()}`}>{texte}</span>;
}

/**
 * US5 - Bandeau « Votre réservation a expiré » (SCRUM-61) : la réservation n'a pas été honorée avant la limite de
 * présentation, et le serveur a remis la place à disposition. Affiché pendant 24 h, jusqu'à ce que le conducteur le
 * ferme ; une notification du navigateur l'accompagne si elles sont autorisées.
 */
export function AvisExpiration({ reservations }) {
  const [ecartees, setEcartees] = useState([]);
  const aSignaler = expirationsASignaler(reservations).filter((r) => !ecartees.includes(r.id));
  const derniere = aSignaler[0];
  const texte = derniere
    ? `Vous ne vous êtes pas présenté avant ${formatHeure(derniere.clotureeLe)} : la place ${derniere.place} du ${derniere.parking} a été remise à disposition.`
    : null;

  useEffect(() => {
    if (derniere) notifierExpiration(derniere, texte);
  }, [derniere?.id]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!derniere) return null;

  function fermer() {
    marquerExpirationsVues(aSignaler);
    setEcartees((liste) => [...liste, ...aSignaler.map((r) => r.id)]);
  }

  return (
    <section className="res-avis" role="status" aria-labelledby="res-avis-titre">
      <span className="res-avis-icone" aria-hidden="true">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <circle cx="12" cy="12" r="8.5" />
          <polyline points="12 7.5 12 12 15 14" />
        </svg>
      </span>
      <div>
        <strong id="res-avis-titre">
          {aSignaler.length > 1 ? `${aSignaler.length} réservations ont expiré` : "Votre réservation a expiré"}
        </strong>
        <p>{texte}</p>
        <div className="res-avis-actions">
          <Link to={`/choisir-place?parkingId=${derniere.parkingId}`} onClick={fermer}>
            Réserver à nouveau
          </Link>
          <Link to={`/reservation-detail?id=${derniere.id}`}>Voir la réservation</Link>
        </div>
      </div>
      <button type="button" onClick={fermer} className="res-avis-fermer" aria-label="Masquer ce message">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" aria-hidden="true">
          <line x1="6" y1="6" x2="18" y2="18" />
          <line x1="18" y1="6" x2="6" y2="18" />
        </svg>
      </button>
    </section>
  );
}

/** Message d'erreur d'un écran de réservation, annoncé tout de suite aux lecteurs d'écran. */
export function ErreurReservationMessage({ children, id }) {
  return (
    <div id={id} role="alert" className="res-erreur">
      {children}
    </div>
  );
}

/** Les survols, le focus clavier, la fenêtre de confirmation et les tailles selon l'écran ne s'écrivent pas en styles en ligne. */
export const STYLES_RESERVATION = `
  .res-titre { margin: 0; font-size: 16px; font-weight: 800; }
  .res-texte { margin: 0; font-size: 14px; line-height: 1.5; color: ${theme.muted}; }
  .res-texte strong { color: ${theme.ink}; }
  .res-lien { color: ${theme.accent}; font-weight: 700; text-decoration: none; }
  .res-lien:hover { text-decoration: underline; }
  .res-lien:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; border-radius: 4px; }

  .res-erreur { display: flex; flex-direction: column; gap: 6px; padding: 14px 16px; border-radius: 12px; background: #FEF2F2; border: 1px solid #FECACA; color: #991B1B; font-size: 14px; line-height: 1.45; }
  .res-erreur strong { font-size: 14.5px; }
  .res-erreur a, .res-erreur button { align-self: flex-start; color: #991B1B; font-weight: 700; }
  .res-erreur button { cursor: pointer; padding: 0; border: none; background: none; font: inherit; font-weight: 700; text-decoration: underline; }
  .res-erreur a:focus-visible, .res-erreur button:focus-visible { outline: 3px solid #991B1B; outline-offset: 2px; border-radius: 4px; }

  /* Place réservée : en-tête des écrans de réservation */
  .res-place { flex-direction: row; align-items: center; gap: 14px; }
  .res-place-numero {
    flex-shrink: 0; min-width: 56px; height: 56px; padding: 0 8px; box-sizing: border-box; border-radius: 14px;
    display: flex; align-items: center; justify-content: center;
    background: #E8F0FD; color: ${theme.accent}; font-size: 17px; font-weight: 800;
  }
  .res-place > div { min-width: 0; display: flex; flex-direction: column; gap: 2px; }
  .res-place strong { font-size: 15.5px; font-weight: 800; overflow-wrap: anywhere; }
  .res-place span { font-size: 13px; color: ${theme.muted}; }

  /* Choix du créneau : groupes de boutons radio présentés comme des pastilles */
  .res-groupe { margin: 0; padding: 0; border: none; min-width: 0; display: flex; flex-direction: column; gap: 10px; }
  .res-groupe legend { padding: 0; margin-bottom: 10px; font-size: 14px; font-weight: 700; color: ${theme.ink}; }
  .res-choix { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
  .res-choix label { position: relative; display: block; }
  .res-choix input { position: absolute; inset: 0; width: 100%; height: 100%; margin: 0; opacity: 0; cursor: pointer; }
  .res-choix span {
    display: flex; align-items: center; justify-content: center; min-height: 48px; padding: 0 8px; box-sizing: border-box;
    border-radius: 12px; border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink};
    font-size: 14px; font-weight: 700; text-align: center;
    transition: background 0.15s ease, color 0.15s ease, border-color 0.15s ease;
  }
  .res-choix input:checked + span { background: ${theme.accent}; border-color: ${theme.accent}; color: #FFFFFF; }
  .res-choix input:focus-visible + span { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  @media (hover: hover) { .res-choix input:not(:checked):hover + span { border-color: ${theme.accent}; } }
  .res-champ { display: flex; flex-direction: column; gap: 6px; }
  .res-champ label { font-size: 13px; font-weight: 700; color: ${theme.ink}; }
  .res-champ input, .res-champ select {
    min-height: 50px; padding: 0 14px; box-sizing: border-box; width: 100%; border-radius: 12px;
    border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink}; font: 600 15px inherit; font-family: inherit;
  }
  .res-champ input:focus-visible, .res-champ select:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .res-champ input[aria-invalid="true"] { border-color: ${theme.danger}; }
  .res-champ small { font-size: 12.5px; color: ${theme.muted}; }
  .res-resume { margin: 0; padding: 12px 14px; border-radius: 12px; background: ${theme.stat}; font-size: 14px; line-height: 1.5; color: ${theme.muted}; }
  .res-resume strong { color: ${theme.ink}; }

  /* Statut d'une réservation */
  .res-statut { display: inline-block; padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 700; white-space: nowrap; }
  .res-statut--confirmee { background: #E8F0FD; color: #174EA6; }
  .res-politique { margin: 0; padding: 10px 12px; border-radius: 10px; background: #F0FDF4; color: #15803D; font-size: 14px; font-weight: 600; }
  .res-politique--non { background: #FFF7ED; color: #C2410C; }
  .res-statut--avenir { background: #F3F4F6; color: #374151; }
  .res-statut--honoree { background: ${theme.successBg}; color: ${theme.successText}; }
  .res-statut--annulee { background: ${theme.chip}; color: ${theme.muted}; }
  .res-statut--expiree { background: ${theme.warningBg}; color: ${theme.warningText}; }

  /* Détail d'une réservation */
  .res-etat { align-items: center; text-align: center; padding: 26px 18px 22px; gap: 10px; }
  .res-etat-icone { width: 60px; height: 60px; border-radius: 50%; display: flex; align-items: center; justify-content: center; color: #FFFFFF; }
  .res-etat--confirmee .res-etat-icone, .res-etat--honoree .res-etat-icone { background: ${theme.success}; }
  .res-etat--annulee .res-etat-icone { background: ${theme.muted}; }
  .res-etat--expiree .res-etat-icone { background: ${theme.warning}; }
  .res-etat h2 { margin: 0; font-size: 20px; font-weight: 800; }
  .res-reference { padding: 8px 16px; border-radius: 10px; border: 1px dashed ${theme.borderStrong}; font: 800 20px ui-monospace, SFMono-Regular, Menlo, monospace; letter-spacing: 0.06em; }
  .res-reference small { display: block; font: 600 11.5px -apple-system, Segoe UI, Roboto, Arial, sans-serif; letter-spacing: 0.04em; text-transform: uppercase; color: ${theme.muted}; }
  .res-compte { padding: 14px 16px; border-radius: 14px; background: ${theme.ink}; color: #FFFFFF; display: flex; flex-direction: column; gap: 4px; }
  .res-compte span { font-size: 13px; color: #C9D0DA; }
  .res-compte strong { font-size: 22px; font-weight: 800; font-variant-numeric: tabular-nums; }
  .res-compte--urgent { background: #9A3412; }
  .res-compte--urgent span { color: #FFEDD5; }
  .res-bouton-danger { background: ${theme.surface}; color: #B91C1C; border-color: #F5B5B5; }

  /* Fenêtre de confirmation de l'annulation */
  .res-dialogue { width: min(420px, calc(100vw - 32px)); padding: 22px; box-sizing: border-box; border: none; border-radius: 18px; background: ${theme.surface}; color: ${theme.ink}; box-shadow: 0 24px 60px rgba(18, 21, 28, 0.28); font-family: inherit; }
  .res-dialogue::backdrop { background: rgba(18, 21, 28, 0.5); }
  .res-dialogue h2 { margin: 0 0 8px; font-size: 18px; font-weight: 800; }
  .res-dialogue p { margin: 0 0 18px; font-size: 14px; line-height: 1.5; color: ${theme.muted}; }
  .res-dialogue-actions { display: flex; flex-direction: column; gap: 8px; }

  /* Bandeau d'expiration (SCRUM-61) */
  .res-avis {
    display: flex; align-items: flex-start; gap: 12px; padding: 14px 14px 14px 16px; border-radius: 16px;
    background: ${theme.warningBg}; border: 1px solid ${theme.warningBorder}; color: ${theme.warningText};
    animation: sta-apparition 0.2s ease-out;
  }
  .res-avis-icone { flex-shrink: 0; width: 36px; height: 36px; border-radius: 10px; display: flex; align-items: center; justify-content: center; background: #FDE2B8; }
  .res-avis > div { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 4px; }
  .res-avis strong { font-size: 15px; font-weight: 800; }
  .res-avis p { margin: 0; font-size: 13.5px; line-height: 1.45; }
  .res-avis-actions { display: flex; flex-wrap: wrap; gap: 4px 16px; margin-top: 4px; }
  .res-avis-actions a { color: ${theme.warningText}; font-size: 13.5px; font-weight: 800; }
  .res-avis-actions a:focus-visible, .res-avis-fermer:focus-visible { outline: 3px solid ${theme.warningText}; outline-offset: 2px; border-radius: 6px; }
  .res-avis-fermer {
    flex-shrink: 0; width: 36px; height: 36px; margin: -6px -6px 0 0; border: none; border-radius: 10px; cursor: pointer;
    display: flex; align-items: center; justify-content: center; background: transparent; color: ${theme.warningText};
  }
  @media (hover: hover) { .res-avis-fermer:hover { background: #FDE2B8; } }
  @media (prefers-reduced-motion: reduce) { .res-avis { animation: none; } }

  /* Liste « Mes réservations » */
  .res-liste { margin: 0; padding: 0; list-style: none; display: flex; flex-direction: column; }
  .res-liste li + li { border-top: 1px solid ${theme.border}; }
  .res-liste a { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 14px 0; color: ${theme.ink}; text-decoration: none; }
  .res-liste a:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; border-radius: 6px; }
  .res-liste a > span:first-child { min-width: 0; display: flex; flex-direction: column; gap: 3px; }
  .res-liste strong { font-size: 14.5px; font-weight: 700; overflow-wrap: anywhere; }
  .res-liste small { font-size: 12.5px; color: ${theme.muted}; }
  @media (hover: hover) { .res-liste a:hover strong { text-decoration: underline; } }

  @media (min-width: 480px) {
    .res-choix { grid-template-columns: repeat(4, minmax(0, 1fr)); }
    .res-choix--arrivee { grid-template-columns: repeat(3, minmax(0, 1fr)); }
    .res-dialogue-actions { flex-direction: row-reverse; }
    .res-dialogue-actions .sta-bouton { flex: 1; }
  }
  @media (prefers-reduced-motion: reduce) { .res-choix span { transition: none; } }
`;
