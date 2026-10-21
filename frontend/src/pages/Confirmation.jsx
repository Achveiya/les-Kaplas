/**
 * Écran : Paiement validé + reçu
 * User Story : US2 – Payer le stationnement depuis l'application (écran de confirmation et reçu)
 * Responsable : Mélissa Tefit (repris de Léo Wimart)
 *
 * Maquette de référence : artboard "6. Confirmation (US2)"
 *
 * Le paiement est une SIMULATION : aucun prestataire n'est appelé et rien n'est débité.
 *
 * Affiché après un paiement accepté (/confirmation?paiementId=7), pour un nouveau stationnement comme pour
 * une prolongation. Récupère le paiement et son stationnement (GET /api/paiements/{id}) : montant, heure de
 * fin, et le reçu consultable dans l'application.
 * Le reçu ne contient jamais le numéro de carte : l'API ne le renvoie pas et le serveur ne le conserve pas.
 * Si le paiement a été fait par un conducteur connecté (US16), l'écran et le reçu reprennent son nom
 * ("Camille M.") ; pour un paiement sans compte ils ne changent pas.
 *
 * "Voir mon stationnement" mène au suivi du stationnement en cours (StationnementActif.jsx).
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
`;
