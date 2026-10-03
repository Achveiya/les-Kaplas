/**
 * Écran : Prolonger mon stationnement
 * User Story : US4 (scénario "Prolongation du stationnement") / US17 – Prolonger mon stationnement à distance
 * Responsable : Mélissa Tefit (repris de Guillaume Derville)
 *
 * Maquette de référence : artboard "8. Prolongation (US17)"
 *
 * Le conducteur choisit la durée à ajouter (+15 / +30 / +60 min) : l'écran affiche la nouvelle
 * heure de fin et le complément à payer (tarif horaire x durée ajoutée). "Confirmer la prolongation"
 * enregistre la nouvelle fin (PATCH /api/stationnements/{id}/prolonger) puis revient à l'écran
 * du stationnement en cours.
 *
 * Le paiement du complément n'est pas encore encaissé : il sera branché sur le module de paiement (US2).
 */
import React, { useEffect, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { fetchStationnement, prolongerStationnement } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import {
  BarreAction,
  EcranStationnement,
  EnTeteEcran,
  formatEuros,
  formatHeure,
  lireStationnementId,
} from "../components/Stationnement";
import { theme } from "../theme";

/** Durées proposées, en minutes ; la deuxième est sélectionnée à l'ouverture. */
const DUREES_MIN = [15, 30, 60];
const DUREE_PAR_DEFAUT_MIN = 30;

export default function Prolongation() {
  const [parametres] = useSearchParams();
  const stationnementId = lireStationnementId(parametres);
  const navigate = useNavigate();
  const retour = `/stationnement-actif?stationnementId=${stationnementId}`;

  const [stationnement, setStationnement] = useState(null);
  const [minutes, setMinutes] = useState(DUREE_PAR_DEFAUT_MIN);
  const [erreur, setErreur] = useState(null);
  const [envoi, setEnvoi] = useState(false);

  useEffect(() => {
    let annule = false;
    fetchStationnement(stationnementId)
      .then((data) => {
        if (!annule) setStationnement(data);
      })
      .catch(() => {
        if (!annule) setErreur("Impossible de charger ce stationnement.");
      });
    return () => {
      annule = true;
    };
  }, [stationnementId]);

  function confirmer() {
    setEnvoi(true);
    setErreur(null);
    prolongerStationnement(stationnementId, minutes)
      .then((data) => navigate(retour, { replace: true, state: { prolongeJusqua: data.finPrevue } }))
      .catch(() => {
        setErreur("La prolongation a été refusée : le stationnement est peut-être déjà terminé.");
        setEnvoi(false);
      });
  }

  const prolongeable = stationnement?.statut === "EN_COURS";
  const nouvelleFin = stationnement && new Date(stationnement.finPrevue).getTime() + minutes * 60_000;
  const complement = stationnement?.tarifHoraire != null ? (stationnement.tarifHoraire * minutes) / 60 : null;

  return (
    <EcranStationnement>
      <EnTeteEcran titre="Prolonger le stationnement" retour={retour} libelleRetour="Retour au stationnement en cours" />

      <BandeauDemo />

      {erreur && (
        <div role="alert" style={styles.erreur}>
          {erreur}
        </div>
      )}
      {!erreur && !stationnement && (
        <div role="status" aria-label="Chargement du stationnement" className="sta-squelette" style={{ height: 300, borderRadius: 16 }} />
      )}

      {stationnement && !prolongeable && (
        <section role="alert" className="sta-carte" style={{ alignItems: "center", textAlign: "center", padding: "26px 18px" }}>
          <div style={{ fontSize: 18, fontWeight: 800 }}>Ce stationnement est terminé</div>
          <div style={{ fontSize: 14, color: theme.muted, lineHeight: 1.45 }}>
            Il a pris fin à {formatHeure(stationnement.finPrevue)} et ne peut plus être prolongé.
          </div>
          <Link to="/" className="sta-bouton sta-bouton--secondaire sta-bouton--compact">
            Trouver une place
          </Link>
        </section>
      )}

      {prolongeable && (
        <>
          {/* Heure de fin actuelle et nouvelle heure de fin */}
          <section aria-live="polite" style={{ textAlign: "center", padding: "10px 0 4px" }}>
            <div style={styles.libelleHeure}>Fin actuelle</div>
            <div style={{ fontSize: 26, fontWeight: 800 }}>{formatHeure(stationnement.finPrevue)}</div>
            <FlecheIcon />
            <div style={styles.libelleHeure}>Nouvelle fin</div>
            <div style={{ fontSize: 34, fontWeight: 800, color: theme.accent }}>{formatHeure(nouvelleFin)}</div>
          </section>

          <section>
            <h2 style={{ margin: "0 0 10px", fontSize: 14, fontWeight: 700 }}>Ajouter</h2>
            <div role="group" aria-label="Durée à ajouter" style={{ display: "grid", gridTemplateColumns: "repeat(3, minmax(0, 1fr))", gap: 8 }}>
              {DUREES_MIN.map((duree) => {
                const actif = duree === minutes;
                return (
                  <button
                    key={duree}
                    onClick={() => setMinutes(duree)}
                    aria-pressed={actif}
                    className="sta-choix"
                    style={{
                      cursor: "pointer",
                      minHeight: 48,
                      borderRadius: 12,
                      fontSize: 14,
                      fontWeight: 700,
                      fontFamily: "inherit",
                      background: actif ? theme.accent : theme.surface,
                      color: actif ? "#FFFFFF" : theme.ink,
                      border: `1px solid ${actif ? theme.accent : theme.borderStrong}`,
                      transition: "background 0.15s ease, color 0.15s ease, border-color 0.15s ease",
                    }}
                  >
                    +{duree} min
                  </button>
                );
              })}
            </div>
          </section>

          {complement != null && (
            <section className="sta-carte" style={{ padding: "16px 18px" }}>
              <div className="sta-ligne" style={{ alignItems: "center" }}>
                Complément à payer
                <strong style={{ fontSize: 18, fontWeight: 800 }}>{formatEuros(complement)}</strong>
              </div>
            </section>
          )}

          <BarreAction>
            <button onClick={confirmer} disabled={envoi} className="sta-bouton">
              {envoi ? "Prolongation en cours..." : "Confirmer la prolongation"}
            </button>
            <p className="sta-note">Paiement simulé : le module de paiement (US2) n'est pas encore branché.</p>
          </BarreAction>
        </>
      )}
    </EcranStationnement>
  );
}

function FlecheIcon() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke={theme.mutedLight} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" style={{ display: "block", margin: "10px auto" }}>
      <line x1="12" y1="5" x2="12" y2="19" />
      <polyline points="6 13 12 19 18 13" />
    </svg>
  );
}

const styles = {
  libelleHeure: { fontSize: 13, color: theme.muted },
  erreur: {
    padding: 16,
    borderRadius: 12,
    background: "#FEF2F2",
    border: "1px solid #FECACA",
    color: theme.danger,
    fontSize: 13.5,
    textAlign: "center",
  },
};
