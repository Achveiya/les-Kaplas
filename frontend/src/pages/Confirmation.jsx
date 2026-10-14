/**
 * Écran : Paiement validé / Confirmation + Reçu et Notification de réservation
 * User Story : US2 – Payer le stationnement / US5 – Réservation de place
 */
import React, { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { fetchPaiement } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import { BarreAction, EcranStationnement, EnTeteEcran, formatEuros, formatHeure } from "../components/Stationnement";
import { theme } from "../theme";
import { formatAjout, formatDuree } from "./Paiement";

const NOMS_MOYENS = { CB: "Carte bancaire", APPLE_PAY: "Apple Pay" };
const formatDateFr = new Intl.DateTimeFormat("fr-FR", { dateStyle: "long", timeStyle: "short" });

export default function Confirmation() {
  const [parametres] = useSearchParams();
  const paiementId = parametres.get("paiementId");

  const [paiement, setPaiement] = useState(null);
  const [erreur, setErreur] = useState(null);
  const [recuOuvert, setRecuOuvert] = useState(false);

  // États pour la notification de confirmation de réservation
  const [bandeauVisible, setBandeauVisible] = useState(true);
  const [voirDetailNotif, setVoirDetailNotif] = useState(false);

  useEffect(() => {
    if (!paiementId) {
      setErreur("Aucun paiement à afficher.");
      return;
    }
    let annule = false;
    fetchPaiement(paiementId)
      .then((data) => {
        if (!annule) setPaiement(data);
      })
      .catch(() => {
        if (!annule) setErreur("Impossible de retrouver ce paiement.");
      });
    return () => {
      annule = true;
    };
  }, [paiementId]);

  return (
    <EcranStationnement>
      <style>{STYLES_CONFIRMATION}</style>
      <EnTeteEcran titre={paiement ? "Paiement validé" : "Paiement"} retour="/" libelleRetour="Retour à la carte" />

      <BandeauDemo />

      {/* 1. BANDEAU VERT DE NOTIFICATION DE CONFIRMATION */}
      {bandeauVisible && (
        <div
          className="bandeau-confirmation"
          onClick={() => setVoirDetailNotif(true)}
          role="button"
          tabIndex={0}
        >
          <div className="bandeau-contenu">
            <span className="bandeau-icone">✓</span>
            <div>
              <strong>Votre réservation est confirmée !</strong>
              <p>Un e-mail de confirmation vous a été envoyé. <u>Cliquez pour voir les détails</u>.</p>
            </div>
          </div>
          <button
            type="button"
            className="bandeau-fermer"
            onClick={(e) => {
              e.stopPropagation();
              setBandeauVisible(false);
            }}
          >
            ✕
          </button>
        </div>
      )}

      {/* 2. MODAL DÉTAILS DE LA NOTIFICATION (RÈGLES MÉTIER) */}
      {voirDetailNotif && (
        <div className="modal-overlay" onClick={() => setVoirDetailNotif(false)}>
          <div className="modal-carte" onClick={(e) => e.stopPropagation()}>
            <div className="modal-entete">
              <h3>Détails de la confirmation</h3>
              <button type="button" onClick={() => setVoirDetailNotif(false)}>✕</button>
            </div>
            <div className="modal-corps">
              <p className="modal-succes-text">✓ Notification envoyée avec succès</p>

              <div className="modal-recap">
                <div className="modal-item">
                  <span className="modal-label">Parking</span>
                  <strong>{paiement?.parking || "Parking Gare Centrale"}</strong>
                </div>
                <div className="modal-item">
                  <span className="modal-label">Numéro de place</span>
                  <strong>Place {paiement?.place || "A07"}</strong>
                </div>
                <div className="modal-item">
                  <span className="modal-label">Heure limite d'arrivée</span>
                  <strong style={{ color: "#d97706" }}>
                    {paiement?.finPrevue ? formatHeure(paiement.finPrevue) : "12:09"}
                  </strong>
                </div>
              </div>

              <p className="modal-note">
                Un e-mail récapitulatif contenant votre référence unique a été transmis à votre adresse.
              </p>
            </div>
            <button
              type="button"
              className="modal-bouton-fermer"
              onClick={() => setVoirDetailNotif(false)}
            >
              Compris
            </button>
          </div>
        </div>
      )}

      {erreur && (
        <div role="alert" className="conf-erreur">
          <strong>{erreur}</strong>
          <Link to="/">Retour à la carte</Link>
        </div>
      )}

      {!erreur && !paiement && (
        <div role="status" aria-label="Chargement du paiement" className="sta-squelette" style={{ height: 300, borderRadius: 16 }} />
      )}

      {paiement && (
        <>
          <section role="status" className="sta-carte sta-apparition" style={{ alignItems: "center", textAlign: "center", padding: "28px 18px 22px" }}>
            <span className="conf-succes" aria-hidden="true">
              <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="#FFFFFF" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round">
                <polyline points="5 12.5 10 17.5 19 7" />
              </svg>
            </span>
            <div style={{ fontSize: 20, fontWeight: 800 }}>
              {paiement.payeur ? `Merci ${paiement.payeur.split(" ")[0]}, paiement validé` : "Paiement validé"}
            </div>
            <div style={{ fontSize: 40, fontWeight: 800, lineHeight: 1, fontVariantNumeric: "tabular-nums" }}>
              {formatEuros(paiement.montant)}
            </div>
            <div style={{ fontSize: 14.5, color: theme.muted, lineHeight: 1.45 }}>
              Votre stationnement est {paiement.type === "PROLONGATION" ? "prolongé" : "payé"} jusqu'à{" "}
              <strong style={{ color: theme.ink }}>{formatHeure(paiement.finPrevue)}</strong>.
              <br />
              Place {paiement.place} · Zone {paiement.zone} · {paiement.parking}
            </div>
            <div className="conf-simulation">Paiement simulé : aucun débit réel.</div>
          </section>

          <button
            onClick={() => setRecuOuvert((ouvert) => !ouvert)}
            aria-expanded={recuOuvert}
            aria-controls="recu"
            className="sta-bouton sta-bouton--secondaire"
          >
            {recuOuvert ? "Masquer le reçu" : "Voir le reçu"}
          </button>

          {recuOuvert && <Recu paiement={paiement} />}

          <BarreAction>
            <Link
              to={`/stationnement-actif?stationnementId=${paiement.stationnementId}`}
              state={paiement.type === "PROLONGATION" ? { prolongeJusqua: paiement.finPrevue } : undefined}
              className="sta-bouton"
            >
              Voir mon stationnement
            </Link>
          </BarreAction>
        </>
      )}
    </EcranStationnement>
  );
}

function Recu({ paiement }) {
  const prolongation = paiement.type === "PROLONGATION";
  const dureeMinutes = Math.round((new Date(paiement.periodeFin) - new Date(paiement.periodeDebut)) / 60_000);

  return (
    <section id="recu" className="sta-carte sta-apparition" aria-label="Reçu du paiement">
      <div style={{ display: "flex", alignItems: "baseline", justifyContent: "space-between", gap: 12 }}>
        <h2 style={{ margin: 0, fontSize: 16, fontWeight: 800 }}>Reçu</h2>
        <span style={{ fontSize: 12.5, color: theme.muted }}>Park &amp; See</span>
      </div>
      <div className="sta-lignes">
        <div className="sta-ligne">
          Référence <strong>{paiement.referenceTransaction}</strong>
        </div>
        <div className="sta-ligne">
          Objet <strong>{prolongation ? "Prolongation du stationnement" : "Stationnement"}</strong>
        </div>
        <div className="sta-ligne">
          Date <strong>{formatDateFr.format(new Date(paiement.datePaiement))}</strong>
        </div>
        {paiement.payeur && (
          <div className="sta-ligne">
            Compte <strong>{paiement.payeur}</strong>
          </div>
        )}
        <div className="sta-ligne">
          Parking
          <strong>
            {paiement.parking}
            <span className="conf-detail">{paiement.adresse}</span>
          </strong>
        </div>
        <div className="sta-ligne">
          Place
          <strong>
            {paiement.place} · Zone {paiement.zone} · Niveau {paiement.niveau}
          </strong>
        </div>
        <div className="sta-ligne">
          Véhicule <strong>{paiement.immatriculation}</strong>
        </div>
        <div className="sta-ligne">
          {prolongation ? "Période ajoutée" : "Période"}
          <strong>
            {formatHeure(paiement.periodeDebut)} → {formatHeure(paiement.periodeFin)}
            <span className="conf-detail">{prolongation ? formatAjout(dureeMinutes) : formatDuree(dureeMinutes)}</span>
          </strong>
        </div>
        <div className="sta-ligne">
          Tarif <strong>{formatEuros(paiement.tarifHoraire)} / h</strong>
        </div>
        <div className="sta-ligne">
          Moyen de paiement <strong>{NOMS_MOYENS[paiement.moyen] ?? paiement.moyen}</strong>
        </div>
        <div className="sta-ligne conf-total">
          Total payé <strong>{formatEuros(paiement.montant)}</strong>
        </div>
      </div>
      <p className="sta-note" style={{ textAlign: "left" }}>
        Paiement simulé : aucun débit réel. Ce reçu n'a pas de valeur comptable.
      </p>
    </section>
  );
}

const STYLES_CONFIRMATION = `
  .conf-succes {
    width: 60px; height: 60px; border-radius: 50%; display: flex; align-items: center; justify-content: center;
    background: ${theme.success};
  }
  .conf-simulation {
    padding: 6px 12px; border-radius: 999px; border: 1px dashed ${theme.borderStrong};
    color: ${theme.muted}; font-size: 12.5px; font-weight: 600;
  }
  .conf-detail { display: block; font-size: 12.5px; font-weight: 500; color: ${theme.muted}; }
  .conf-total { font-size: 14.5px; color: ${theme.ink}; font-weight: 700; }
  .conf-total strong { font-size: 18px; font-weight: 800; }
  .conf-erreur {
    display: flex; flex-direction: column; gap: 4px; padding: 14px 16px; border-radius: 12px;
    background: #FEF2F2; border: 1px solid #FECACA; color: #991B1B; font-size: 13.5px;
  }
  .conf-erreur a { color: #991B1B; font-weight: 700; }

  /* Bandeau vert de confirmation en haut */
  .bandeau-confirmation {
    display: flex;
    align-items: center;
    justify-content: space-between;
    background-color: #dcfce7;
    border: 1px solid #86efac;
    color: #166534;
    padding: 12px 16px;
    border-radius: 12px;
    margin-bottom: 20px;
    cursor: pointer;
    transition: transform 0.15s ease, box-shadow 0.15s ease;
  }

  .bandeau-confirmation:hover {
    transform: translateY(-1px);
    box-shadow: 0 4px 12px rgba(22, 101, 52, 0.12);
  }

  .bandeau-contenu {
    display: flex;
    align-items: center;
    gap: 12px;
  }

  .bandeau-icone {
    background: #166534;
    color: #ffffff;
    width: 24px;
    height: 24px;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 13px;
    font-weight: bold;
    flex-shrink: 0;
  }

  .bandeau-contenu p {
    margin: 2px 0 0;
    font-size: 13px;
    color: #15803d;
  }

  .bandeau-fermer {
    background: none;
    border: none;
    color: #166534;
    font-size: 16px;
    cursor: pointer;
    padding: 4px;
  }

  /* Modal de détail de confirmation */
  .modal-overlay {
    position: fixed;
    top: 0; left: 0; right: 0; bottom: 0;
    background: rgba(0, 0, 0, 0.45);
    display: flex;
    align-items: center;
    justify-content: center;
    z-index: 1000;
    padding: 16px;
  }

  .modal-carte {
    background: #ffffff;
    border-radius: 16px;
    width: 100%;
    max-width: 420px;
    padding: 20px;
    box-shadow: 0 10px 25px rgba(0, 0, 0, 0.15);
    animation: modal-apparition 0.2s ease-out;
  }

  @keyframes modal-apparition {
    from { opacity: 0; transform: scale(0.95); }
    to { opacity: 1; transform: scale(1); }
  }

  .modal-entete {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 16px;
  }

  .modal-entete h3 { margin: 0; font-size: 18px; color: #1e293b; }
  .modal-entete button { background: none; border: none; font-size: 18px; cursor: pointer; color: #64748b; }

  .modal-succes-text {
    color: #166534;
    font-weight: 700;
    font-size: 14px;
    margin-top: 0;
  }

  .modal-recap {
    background: #f8fafc;
    border-radius: 12px;
    padding: 12px 16px;
    margin: 16px 0;
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  .modal-item {
    display: flex;
    justify-content: space-between;
    font-size: 14px;
  }

  .modal-label { color: #64748b; }

  .modal-note {
    font-size: 12.5px;
    color: #64748b;
    line-height: 1.4;
    margin-bottom: 20px;
  }

  .modal-bouton-fermer {
    width: 100%;
    padding: 12px;
    background: #2563eb;
    color: #ffffff;
    border: none;
    border-radius: 10px;
    font-weight: 700;
    font-size: 14px;
    cursor: pointer;
  }
`;