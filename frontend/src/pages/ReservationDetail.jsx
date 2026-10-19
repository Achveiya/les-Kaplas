/**
 * Écran : Ma réservation
 * User Story : US5 – Réserver une place à l'avance (SCRUM-60)
 * Responsable : Mélissa Tefit
 *
 * Confirmation et suivi d'une réservation : /reservation-detail?id=4 (GET /api/reservations/{id}).
 * Ouvert après la confirmation (Reservation.jsx) et depuis « Mes réservations » (MonCompte.jsx).
 *
 * - Réservation en cours : la référence RES-…, le créneau, le temps qu'il reste pour se présenter,
 *   « Je suis arrivé : payer ma place » (écran de paiement existant, Paiement.jsx) et « Annuler ma réservation »,
 *   avec une demande de confirmation (DELETE /api/reservations/{id}).
 * - Réservation utilisée, annulée ou expirée : son état, et de quoi repartir (suivi du stationnement ou carte).
 * Le temps restant est recalculé à l'écran ; quand la limite de présentation est atteinte, la réservation est
 * relue : le serveur la donne alors comme expirée.
 *
 * Un conducteur ne voit que ses propres réservations ; sans session, l'écran renvoie à la connexion.
 */
import React, { useEffect, useRef, useState } from "react";
import { Link, Navigate, useLocation, useSearchParams } from "react-router-dom";
import {
  ErreurReservationMessage,
  STYLES_RESERVATION,
  StatutReservation,
  formatDateHeure,
  formatJourHeure,
  formatReste,
} from "../components/Reservation";
import { EcranStationnement, EnTeteEcran, formatEuros, formatHeure } from "../components/Stationnement";
import { DELAI_PRESENTATION_MIN, annulerReservation, fetchReservation } from "../reservations";
import { useSession } from "../session";
import { formatDuree } from "./Paiement";

const MES_RESERVATIONS = "/mon-compte?vue=reservations";
const DUREES_PAIEMENT = [30, 60, 120, 180];

function dureePaiementLaPlusProche(dureeMinutes) {
  return DUREES_PAIEMENT.reduce((proche, duree) =>
    Math.abs(duree - dureeMinutes) <= Math.abs(proche - dureeMinutes) ? duree : proche
  );
}

const SEUIL_URGENCE_MS = 5 * 60_000;
const TITRES = {
  CONFIRMEE: "Réservation confirmée",
  HONOREE: "Réservation utilisée",
  ANNULEE: "Réservation annulée",
  EXPIREE: "Réservation expirée",
};

export default function ReservationDetail() {
  const session = useSession();
  const location = useLocation();
  const [parametres] = useSearchParams();
  const reservationId = parametres.get("id");
  const nouvelle = location.state?.nouvelle === true;
  const [reservation, setReservation] = useState(null);
  const [erreur, setErreur] = useState(null);
  const [essai, setEssai] = useState(0);
  const [annulation, setAnnulation] = useState({ envoi: false, erreur: null });
  // État de la modal de notification
  const [voirDetailNotif, setVoirDetailNotif] = useState(false);
  const dialogue = useRef(null);
  const boutonGarder = useRef(null);

  function demanderAnnulation() {
    dialogue.current?.showModal();
    boutonGarder.current?.focus();
  }

  const [maintenant, setMaintenant] = useState(() => Date.now());

  useEffect(() => {
    const minuterie = setInterval(() => setMaintenant(Date.now()), 1000);
    return () => clearInterval(minuterie);
  }, []);

  const connecte = session != null;

  useEffect(() => {
    if (!connecte || !reservationId) return undefined;
    let annule = false;
    setErreur(null);
    fetchReservation(reservationId)
      .then((lue) => {
        if (!annule) setReservation(lue);
      })
      .catch((echec) => {
        if (!annule) setErreur({ code: echec.code, message: echec.message ?? "Cette réservation n'a pas pu être chargée." });
      });
    return () => {
      annule = true;
    };
  }, [connecte, reservationId, essai]);

  const limite = reservation ? new Date(reservation.limitePresentation).getTime() : null;
  const echue = reservation?.statut === "CONFIRMEE" && limite != null && maintenant >= limite;

  useEffect(() => {
    if (echue) setEssai((n) => n + 1);
  }, [echue]);

  if (!connecte) return <Navigate to="/connexion" replace state={{ retour: location.pathname + location.search }} />;
  if (!reservationId) return <Navigate to={MES_RESERVATIONS} replace />;

  function confirmerAnnulation() {
    setAnnulation({ envoi: true, erreur: null });
    annulerReservation(reservation.id)
      .then((annulee) => {
        setReservation(annulee);
        setAnnulation({ envoi: false, erreur: null });
        dialogue.current?.close();
      })
      .catch((echec) => {
        setAnnulation({ envoi: false, erreur: echec.message ?? "L'annulation n'a pas pu être enregistrée. Réessayez dans un instant." });
        dialogue.current?.close();
        if (echec.code === "RESERVATION_CLOTUREE") setEssai((n) => n + 1);
      });
  }

  const statut = echue ? "EXPIREE" : reservation?.statut;
  const enCours = statut === "CONFIRMEE";
  const debut = reservation ? new Date(reservation.debut).getTime() : null;
  const dureeMinutes = reservation ? Math.round((new Date(reservation.fin) - new Date(reservation.debut)) / 60_000) : null;

  return (
    <EcranStationnement>
      <style>{STYLES_RESERVATION}</style>
      <EnTeteEcran titre="Ma réservation" retour={MES_RESERVATIONS} libelleRetour="Retour à mes réservations" />
      {erreur && (
        <ErreurReservationMessage>
          <strong>{erreur.message}</strong>
          {erreur.code === "RESERVATION_INCONNUE" ? (
            <Link to={MES_RESERVATIONS}>Voir mes réservations</Link>
          ) : (
            <button type="button" onClick={() => setEssai((n) => n + 1)}>
              Réessayer
            </button>
          )}
        </ErreurReservationMessage>
      )}
      {!erreur && !reservation && (
        <div role="status" aria-label="Chargement de la réservation" className="sta-squelette" style={{ height: 360, borderRadius: 16 }} />
      )}
      {/* BANDEAU VERT DE NOTIFICATION */}
      {reservation?.statut === "CONFIRMEE" && (
        <button
          type="button"
          onClick={() => setVoirDetailNotif(true)}
          style={{
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            backgroundColor: "#dcfce7",
            border: "1px solid #86efac",
            color: "#166534",
            padding: "12px 16px",
            borderRadius: "12px",
            marginBottom: "16px",
            cursor: "pointer",
            textAlign: "left",
            font: "inherit",
          }}
        >
          <div style={{ display: "flex", alignItems: "center", gap: "12px" }}>
            <span
              style={{
                background: "#166534",
                color: "#ffffff",
                borderRadius: "50%",
                width: "24px",
                height: "24px",
                display: "flex",
                alignItems: "center",
                justifyContent: "center",
                fontWeight: "bold",
                flexShrink: 0,
              }}
            >
              ✓
            </span>
            <p style={{ margin: "2px 0 0", fontSize: "13px", color: "#15803d" }}>
              Un e-mail de confirmation vous a été envoyé. <u>Cliquez pour voir les détails</u>.
            </p>
          </div>
        </button>
      )}
      {/* MODAL DÉTAILS DE LA CONFIRMATION */}
      {voirDetailNotif && reservation && (
        <div
          style={{
            position: "fixed",
            top: 0,
            left: 0,
            right: 0,
            bottom: 0,
            background: "rgba(0, 0, 0, 0.5)",
            display: "flex",
            alignItems: "center",
            justifyContent: "center",
            zIndex: 1000,
          }}
          onClick={() => setVoirDetailNotif(false)}
        >
          <div
            style={{
              background: "#ffffff",
              borderRadius: "16px",
              padding: "24px",
              maxWidth: "400px",
              width: "90%",
            }}
            onClick={(e) => e.stopPropagation()}
          >
            <div
              style={{
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                marginBottom: "16px",
              }}
            >
              <h3 style={{ margin: 0, fontSize: "18px" }}>Détails de la confirmation</h3>
              <button
                type="button"
                onClick={() => setVoirDetailNotif(false)}
                style={{ background: "none", border: "none", fontSize: "18px", cursor: "pointer" }}
              >
                ✕
              </button>
            </div>
            <p style={{ color: "#166534", fontWeight: "bold", margin: "0 0 12px" }}>
              ✓ Notification envoyée avec succès
            </p>
            <div
              style={{
                background: "#f8fafc",
                padding: "12px 16px",
                borderRadius: "12px",
                margin: "12px 0",
                display: "flex",
                flexDirection: "column",
                gap: "8px",
              }}
            >
              <div style={{ display: "flex", justifyContent: "space-between", fontSize: "14px" }}>
                <span style={{ color: "#64748b" }}>Parking</span>
                <strong>{reservation.parking}</strong>
              </div>
              <div style={{ display: "flex", justifyContent: "space-between", fontSize: "14px" }}>
                <span style={{ color: "#64748b" }}>Numéro de place</span>
                <strong>Place {reservation.place}</strong>
              </div>
              <div style={{ display: "flex", justifyContent: "space-between", fontSize: "14px" }}>
                <span style={{ color: "#64748b" }}>Heure limite d'arrivée</span>
                <strong style={{ color: "#d97706" }}>
                  {formatHeure(reservation.limitePresentation)}
                </strong>
              </div>
            </div>
            <p style={{ fontSize: "12.5px", color: "#64748b", lineHeight: "1.4", marginBottom: "20px" }}>
              Un e-mail contenant votre référence unique (<strong>{reservation.reference}</strong>) a été transmis à votre adresse.
            </p>
            <button
              type="button"
              onClick={() => setVoirDetailNotif(false)}
              style={{
                width: "100%",
                padding: "12px",
                background: "#2563eb",
                color: "#ffffff",
                border: "none",
                borderRadius: "10px",
                fontWeight: "700",
                cursor: "pointer",
              }}
            >
              Compris
            </button>
          </div>
        </div>
      )}
      {reservation && !erreur && (
        <>
          <section role="status" className={`sta-carte sta-apparition res-etat res-etat--${statut.toLowerCase()}`}>
            <span className="res-etat-icone" aria-hidden="true">
              <IconeStatut statut={statut} />
            </span>
            <h2>{enCours && !nouvelle ? "Réservation en cours" : TITRES[statut]}</h2>
            <p className="res-texte">{messageStatut(statut, reservation, maintenant)}</p>
            <div className="res-reference">
              <small>Référence</small>
              {reservation.reference}
            </div>
          </section>
          {enCours && (
            <div className={`res-compte${limite && limite - maintenant <= SEUIL_URGENCE_MS ? " res-compte--urgent" : ""}`} role="timer" aria-live="off">
              <span>{maintenant < debut ? `Arrivée prévue ${formatJourHeure(debut, maintenant)}` : "Votre créneau a commencé"}</span>
              <strong>
                {maintenant < debut ? `Dans ${formatReste(debut - maintenant)}` : `Il vous reste ${formatReste(limite - maintenant)}`}
              </strong>
              <span>
                Présentez-vous avant {formatHeure(limite)} ({DELAI_PRESENTATION_MIN} min après le début du créneau).
              </span>
            </div>
          )}
          {annulation.erreur && (
            <ErreurReservationMessage>
              <strong>{annulation.erreur}</strong>
            </ErreurReservationMessage>
          )}
          {enCours && (
            <Link to={`/paiement?placeId=${reservation.placeId}&duree=${dureePaiementLaPlusProche(dureeMinutes)}`} className="sta-bouton">
              Je suis arrivé : payer ma place
            </Link>
          )}
          <section className="sta-carte" aria-label="Détail de la réservation">
            <div className="sta-lignes">
              <div className="sta-ligne">
                État
                <strong>
                  <StatutReservation statut={statut} />
                </strong>
              </div>
              <div className="sta-ligne">
                Parking
                <strong>
                  {reservation.parking}
                  <span style={{ display: "block", fontSize: 12.5, fontWeight: 500, opacity: 0.7 }}>{reservation.adresse}</span>
                </strong>
              </div>
              <div className="sta-ligne">
                Place
                <strong>
                  {reservation.place} · Zone {reservation.zone} · Niveau {reservation.niveau}
                </strong>
              </div>
              <div className="sta-ligne">
                Arrivée <strong>{formatDateHeure(reservation.debut)}</strong>
              </div>
              <div className="sta-ligne">
                Fin du créneau
                <strong>
                  {formatDateHeure(reservation.fin)} ({formatDuree(dureeMinutes)})
                </strong>
              </div>
              <div className="sta-ligne">
                Limite de présentation <strong>{formatHeure(reservation.limitePresentation)}</strong>
              </div>
              <div className="sta-ligne">
                Véhicule <strong>{reservation.immatriculation}</strong>
              </div>
              <div className="sta-ligne">
                Montant estimé <strong>{formatEuros(reservation.montantEstime)}</strong>
              </div>
            </div>
            {enCours && (
              <p className="sta-note" style={{ textAlign: "left" }}>
                Réservation gratuite : le stationnement se paie à l'arrivée. Paiement simulé, aucun débit réel.
              </p>
            )}
          </section>
          {enCours && (
            <button type="button" onClick={demanderAnnulation} className="sta-bouton res-bouton-danger">
              Annuler ma réservation
            </button>
          )}
          {statut === "HONOREE" && reservation.stationnementId != null && (
            <Link to={`/stationnement-actif?stationnementId=${reservation.stationnementId}`} className="sta-bouton">
              Voir mon stationnement
            </Link>
          )}
          {(statut === "ANNULEE" || statut === "EXPIREE") && (
            <Link to={`/choisir-place?parkingId=${reservation.parkingId}`} className="sta-bouton">
              Réserver une autre place
            </Link>
          )}
          <dialog ref={dialogue} className="res-dialogue" aria-labelledby="res-dialogue-titre" aria-describedby="res-dialogue-texte">
            <h2 id="res-dialogue-titre">Voulez-vous annuler cette réservation ?</h2>
            <p id="res-dialogue-texte">
              La place {reservation.place} du {reservation.parking} sera remise à disposition des autres conducteurs. Vous pourrez réserver à nouveau tant qu'une place est libre.
            </p>
            <div className="res-dialogue-actions">
              <button type="button" onClick={confirmerAnnulation} disabled={annulation.envoi} className="sta-bouton res-bouton-danger">
                {annulation.envoi ? "Annulation..." : "Oui, annuler"}
              </button>
              <button type="button" ref={boutonGarder} onClick={() => dialogue.current?.close()} disabled={annulation.envoi} className="sta-bouton sta-bouton--secondaire">
                Non, la garder
              </button>
            </div>
          </dialog>
        </>
      )}
    </EcranStationnement>
  );
}

function messageStatut(statut, reservation, maintenant) {
  const lieu = `Place ${reservation.place} · ${reservation.parking}`;
  switch (statut) {
    case "CONFIRMEE":
      return `${lieu}. Elle vous est tenue, ${formatJourHeure(reservation.debut, maintenant)}.`;
    case "HONOREE":
      return `${lieu}. Vous vous êtes présenté : votre stationnement a démarré.`;
    case "ANNULEE":
      return `${lieu}. Vous avez annulé cette réservation : la place a été remise à disposition.`;
    default:
      return `${lieu}. Vous ne vous êtes pas présenté avant ${formatHeure(reservation.limitePresentation)} : la réservation a expiré.`;
  }
}

function IconeStatut({ statut }) {
  const trait = { width: 30, height: 30, viewBox: "0 0 24 24", fill: "none", stroke: "currentColor", strokeWidth: 2.6, strokeLinecap: "round", strokeLinejoin: "round" };
  if (statut === "ANNULEE") {
    return (
      <svg {...trait}>
        <line x1="6.5" y1="6.5" x2="17.5" y2="17.5" />
        <line x1="17.5" y1="6.5" x2="6.5" y2="17.5" />
      </svg>
    );
  }
  if (statut === "EXPIREE") {
    return (
      <svg {...trait}>
        <circle cx="12" cy="12" r="8.5" />
        <polyline points="12 7.5 12 12 15 14" />
      </svg>
    );
  }
  return (
    <svg {...trait}>
      <polyline points="5 12.5 10 17.5 19 7" />
    </svg>
  );
}