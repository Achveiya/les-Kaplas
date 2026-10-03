/**
 * Écran : Stationnement en cours + alerte d'expiration
 * User Story : US4 – Recevoir une alerte avant l'expiration du stationnement
 * Responsable : Mélissa Tefit (repris de Guillaume Derville)
 *
 * Maquette de référence : artboard "7. Stationnement actif (US4)"
 *
 * Récupère le stationnement (GET /api/stationnements/{id}) et affiche le compte à rebours
 * jusqu'à sa fin prévue. Tout se passe dans le navigateur, sans notification poussée par le serveur :
 * - à SEUIL_ALERTE_MIN minutes de la fin, un bandeau annonce l'heure d'expiration, avec en
 *   complément une notification du navigateur si le conducteur l'a autorisée ;
 * - "Prolonger" mène à l'écran de prolongation (Prolongation.jsx) ;
 * - une fois la fin prévue dépassée, le stationnement passe à "expiré" et l'écran l'annonce.
 *
 * Le stationnement suivi est lu dans l'URL : /stationnement-actif?stationnementId=1
 */
import React, { useEffect, useState } from "react";
import { Link, useLocation, useSearchParams } from "react-router-dom";
import { fetchStationnement } from "../api";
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

/** L'alerte se déclenche quand il reste ce nombre de minutes avant la fin prévue. */
const SEUIL_ALERTE_MIN = 10;
/** Le stationnement est relu sur le serveur à cet intervalle (prolongation faite ailleurs, fin anticipée...). */
const RAFRAICHISSEMENT_MS = 60_000;
const CLE_ALERTES_ENVOYEES = "parkandsee.alertesEnvoyees";

export default function StationnementActif() {
  const [parametres] = useSearchParams();
  const stationnementId = lireStationnementId(parametres);
  const prolongeJusqua = useLocation().state?.prolongeJusqua;

  const [stationnement, setStationnement] = useState(null);
  const [erreur, setErreur] = useState(null);
  const [maintenant, setMaintenant] = useState(() => Date.now());
  const [permission, setPermission] = useState(lirePermissionNotifications);

  // Chargement, puis relecture régulière du stationnement.
  useEffect(() => {
    let annule = false;
    const charger = () =>
      fetchStationnement(stationnementId)
        .then((data) => {
          if (annule) return;
          setStationnement(data);
          setErreur(null);
        })
        .catch(() => {
          if (!annule) setErreur("Impossible de charger ce stationnement.");
        });
    charger();
    const minuterie = setInterval(charger, RAFRAICHISSEMENT_MS);
    return () => {
      annule = true;
      clearInterval(minuterie);
    };
  }, [stationnementId]);

  // Horloge du compte à rebours : une mise à jour par seconde.
  useEffect(() => {
    const minuterie = setInterval(() => setMaintenant(Date.now()), 1000);
    return () => clearInterval(minuterie);
  }, []);

  const fin = stationnement ? new Date(stationnement.finPrevue).getTime() : null;
  const restantMs = fin != null ? Math.max(0, fin - maintenant) : null;
  // La fin prévue fait foi dès qu'elle est dépassée, sans attendre la prochaine relecture du serveur.
  const statut = stationnement?.statut === "EN_COURS" && restantMs === 0 ? "EXPIRE" : stationnement?.statut;
  const enCours = statut === "EN_COURS";
  const enAlerte = enCours && restantMs <= SEUIL_ALERTE_MIN * 60_000;

  // Notification du navigateur : une à l'alerte, une à l'expiration, jamais deux fois pour la même fin prévue.
  useEffect(() => {
    if (!stationnement || permission !== "granted") return;
    const heure = formatHeure(stationnement.finPrevue);
    if (enAlerte) {
      notifierUneFois(`alerte|${stationnement.id}|${stationnement.finPrevue}`, "Stationnement bientôt expiré",
        `Votre stationnement expire à ${heure}. Vous pouvez le prolonger depuis l'application.`);
    } else if (statut === "EXPIRE") {
      notifierUneFois(`fin|${stationnement.id}|${stationnement.finPrevue}`, "Stationnement terminé",
        `Votre stationnement a expiré à ${heure}.`);
    }
  }, [stationnement, enAlerte, statut, permission]);

  const lienProlonger = `/prolongation?stationnementId=${stationnementId}`;

  return (
    <EcranStationnement>
      <EnTeteEcran titre={enCours || !stationnement ? "Stationnement en cours" : "Stationnement terminé"} retour="/" libelleRetour="Retour à la carte" />

      <BandeauDemo />

      {erreur && !stationnement && <Message isErreur>{erreur}</Message>}
      {!erreur && !stationnement && <Squelette />}

      {stationnement && (
        <>
          {prolongeJusqua && enCours && (
            <div role="status" className="sta-apparition" style={styles.succes}>
              <CheckIcon />
              Stationnement prolongé jusqu'à {formatHeure(prolongeJusqua)}.
            </div>
          )}

          {enAlerte && (
            <div role="alert" className="sta-apparition" style={styles.alerte}>
              <div style={{ display: "flex", gap: 10 }}>
                <AlerteIcon />
                <div>
                  <div style={{ fontSize: 15, fontWeight: 700 }}>
                    Votre stationnement expire à {formatHeure(stationnement.finPrevue)}
                  </div>
                  <div style={{ fontSize: 13, marginTop: 3 }}>
                    Il reste {formatDureeCourte(restantMs)}. Prolongez-le pour éviter une amende.
                  </div>
                </div>
              </div>
              <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
                <Link to={lienProlonger} className="sta-bouton sta-bouton--compact" style={{ background: theme.warningText, borderColor: theme.warningText }}>
                  Prolonger
                </Link>
                {permission === "default" && (
                  <button onClick={() => demanderPermission(setPermission)} className="sta-bouton sta-bouton--secondaire sta-bouton--compact">
                    Activer les alertes
                  </button>
                )}
              </div>
            </div>
          )}

          {enCours ? (
            <CompteARebours stationnement={stationnement} restantMs={restantMs} enAlerte={enAlerte} />
          ) : (
            <StationnementFini stationnement={stationnement} expire={statut === "EXPIRE"} />
          )}

          <section className="sta-carte" aria-label="Détail du stationnement">
            <div className="sta-ligne">
              Parking <strong>{stationnement.parking}</strong>
            </div>
            <div className="sta-ligne">
              Place
              <strong>
                {stationnement.place} · Zone {stationnement.zone} · Niveau {stationnement.niveau}
              </strong>
            </div>
            <div className="sta-ligne">
              Véhicule <strong>{stationnement.immatriculation}</strong>
            </div>
            {stationnement.tarifHoraire != null && (
              <div className="sta-ligne">
                Tarif <strong>{formatEuros(stationnement.tarifHoraire)} / h</strong>
              </div>
            )}
          </section>

          {enCours && !enAlerte && permission === "default" && (
            <div style={styles.invitation}>
              <span>Être prévenu {SEUIL_ALERTE_MIN} min avant la fin, même si l'onglet est en arrière-plan.</span>
              <button onClick={() => demanderPermission(setPermission)} className="sta-bouton sta-bouton--secondaire sta-bouton--compact" style={{ flexShrink: 0 }}>
                Activer les alertes
              </button>
            </div>
          )}

          <BarreAction>
            {enCours ? (
              <Link to={lienProlonger} className="sta-bouton">
                Prolonger le stationnement
              </Link>
            ) : (
              <Link to="/" className="sta-bouton">
                Trouver une place
              </Link>
            )}
          </BarreAction>
        </>
      )}
    </EcranStationnement>
  );
}

function CompteARebours({ stationnement, restantMs, enAlerte }) {
  const debut = new Date(stationnement.debut).getTime();
  const fin = new Date(stationnement.finPrevue).getTime();
  const ecoulePct = Math.min(100, Math.max(0, ((fin - debut - restantMs) / (fin - debut)) * 100));
  const couleur = enAlerte ? theme.warningText : theme.accent;

  return (
    <section className="sta-carte" style={{ alignItems: "center", padding: "24px 18px 18px" }}>
      <div style={{ fontSize: 13, fontWeight: 700, color: theme.muted }}>Temps restant</div>
      {/* role="timer" : le compte à rebours n'est pas relu à chaque seconde par les lecteurs d'écran. */}
      <div role="timer" style={{ fontSize: 52, fontWeight: 800, lineHeight: 1, color: couleur, fontVariantNumeric: "tabular-nums" }}>
        {formatCompteARebours(restantMs)}
      </div>
      <div
        role="progressbar"
        aria-label="Temps de stationnement écoulé"
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={Math.round(ecoulePct)}
        style={{ alignSelf: "stretch", height: 8, borderRadius: 999, background: theme.chip, overflow: "hidden", marginTop: 4 }}
      >
        <div style={{ width: `${ecoulePct}%`, height: "100%", borderRadius: 999, background: couleur, transition: "width 1s linear" }} />
      </div>
      <div style={{ alignSelf: "stretch", display: "flex", justifyContent: "space-between", fontSize: 13, color: theme.muted }}>
        <span>
          Début <strong style={{ color: theme.ink }}>{formatHeure(stationnement.debut)}</strong>
        </span>
        <span>
          Fin <strong style={{ color: theme.ink }}>{formatHeure(stationnement.finPrevue)}</strong>
        </span>
      </div>
    </section>
  );
}

function StationnementFini({ stationnement, expire }) {
  return (
    <section role="alert" className="sta-carte sta-apparition" style={{ alignItems: "center", textAlign: "center", padding: "26px 18px" }}>
      <span style={styles.pastilleFin}>{expire ? "Expiré" : "Terminé"}</span>
      <div style={{ fontSize: 20, fontWeight: 800 }}>Votre stationnement est terminé</div>
      <div style={{ fontSize: 14, color: theme.muted, lineHeight: 1.45 }}>
        {expire
          ? `Il a expiré à ${formatHeure(stationnement.finPrevue)} et ne peut plus être prolongé. Déplacez votre véhicule ou démarrez un nouveau stationnement pour éviter une amende.`
          : `Il s'est terminé à ${formatHeure(stationnement.finPrevue)}.`}
      </div>
    </section>
  );
}

function Squelette() {
  return (
    <div role="status" aria-label="Chargement du stationnement" style={{ display: "flex", flexDirection: "column", gap: 14 }}>
      <div className="sta-squelette" style={{ height: 168, borderRadius: 16 }} />
      <div className="sta-squelette" style={{ height: 190, borderRadius: 16 }} />
    </div>
  );
}

function Message({ children, isErreur }) {
  return (
    <div
      role={isErreur ? "alert" : "status"}
      style={{
        padding: 16,
        borderRadius: 12,
        background: isErreur ? "#FEF2F2" : theme.surface,
        border: `1px solid ${isErreur ? "#FECACA" : theme.border}`,
        color: isErreur ? theme.danger : theme.muted,
        fontSize: 13.5,
        textAlign: "center",
      }}
    >
      {children}
    </div>
  );
}

function AlerteIcon() {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" style={{ flexShrink: 0, marginTop: 1 }}>
      <circle cx="12" cy="13" r="8" />
      <path d="M12 9v4l2.5 2" />
      <path d="M5 3 2 6M19 3l3 3" />
    </svg>
  );
}

function CheckIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" style={{ flexShrink: 0 }}>
      <polyline points="5 12.5 10 17.5 19 7" />
    </svg>
  );
}

const styles = {
  alerte: {
    display: "flex",
    flexDirection: "column",
    gap: 12,
    padding: 16,
    borderRadius: 16,
    background: theme.warningBg,
    border: `1px solid ${theme.warningBorder}`,
    color: theme.warningText,
  },
  succes: {
    display: "flex",
    alignItems: "center",
    gap: 8,
    padding: "12px 14px",
    borderRadius: 12,
    background: theme.successBg,
    color: theme.successText,
    fontSize: 13.5,
    fontWeight: 700,
  },
  invitation: {
    display: "flex",
    alignItems: "center",
    justifyContent: "space-between",
    gap: 12,
    fontSize: 13,
    color: theme.muted,
    lineHeight: 1.4,
  },
  pastilleFin: {
    padding: "6px 14px",
    borderRadius: 999,
    background: "#FEF2F2",
    color: theme.danger,
    fontSize: 12.5,
    fontWeight: 700,
  },
};

/** "09:42" sous une heure, "1 h 12 min" au-delà. */
function formatCompteARebours(ms) {
  const secondes = Math.ceil(ms / 1000);
  const deux = (n) => String(n).padStart(2, "0");
  if (secondes < 3600) return `${deux(Math.floor(secondes / 60))}:${deux(secondes % 60)}`;
  return `${Math.floor(secondes / 3600)} h ${deux(Math.floor((secondes % 3600) / 60))} min`;
}

/** "9 min", ou "moins d'une minute". */
function formatDureeCourte(ms) {
  const minutes = Math.floor(ms / 60_000);
  return minutes < 1 ? "moins d'une minute" : `${minutes} min`;
}

/** "granted", "denied", "default" (jamais demandée) ou "indisponible" si le navigateur n'a pas de notifications. */
function lirePermissionNotifications() {
  return "Notification" in window ? Notification.permission : "indisponible";
}

function demanderPermission(onReponse) {
  Notification.requestPermission().then(onReponse, () => onReponse("denied"));
}

/** Envoie une notification du navigateur, sauf si elle l'a déjà été pour cette clé (rechargement de la page...). */
function notifierUneFois(cle, titre, texte) {
  try {
    const envoyees = JSON.parse(sessionStorage.getItem(CLE_ALERTES_ENVOYEES)) ?? [];
    if (envoyees.includes(cle)) return;
    new Notification(titre, { body: texte, tag: cle });
    sessionStorage.setItem(CLE_ALERTES_ENVOYEES, JSON.stringify([...envoyees, cle]));
  } catch {
    // Notification refusée par le navigateur (certains mobiles) : le bandeau de l'écran reste le canal principal.
  }
}
