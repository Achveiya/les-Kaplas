/**
 * Rubrique : Calendrier professionnel (Mon compte → Calendrier pro)
 * User Story : SCRUM-34 – Synchroniser ses réservations avec son calendrier professionnel
 * Sous-tâches : SCRUM-77 (connexion), SCRUM-78 (événement créé à la réservation)
 * Responsable : Mélissa Tefit
 *
 * L'utilisateur choisit son calendrier et le connecte : il reçoit une adresse d'abonnement secrète, montrée une
 * seule fois, avec un bouton qui l'ajoute à Google Agenda ou Outlook. Ensuite, ses réservations (et les places qui
 * lui sont attribuées) apparaissent d'elles-mêmes dans son calendrier, sans double saisie.
 */
import React, { useEffect, useState } from "react";
import { Retour } from "./Compte";
import { formatDateHeure } from "./Reservation";
import {
  FOURNISSEURS,
  adresseAbsolue,
  connecterCalendrier,
  deconnecterCalendrier,
  fetchCalendrier,
  libelleFournisseur,
  lienAbonnement,
} from "../calendrier";
import { theme } from "../theme";

export default function CalendrierPro() {
  /** null pendant le chargement, puis { connecte, fournisseur, connecteLe, derniereSynchroLe }. */
  const [etat, setEtat] = useState(null);
  const [fournisseur, setFournisseur] = useState("GOOGLE");
  /** L'adresse d'abonnement, connue seulement juste après la connexion. */
  const [adresse, setAdresse] = useState(null);
  const [envoi, setEnvoi] = useState(false);
  const [erreur, setErreur] = useState(null);
  const [copie, setCopie] = useState(false);

  useEffect(() => {
    let annule = false;
    fetchCalendrier()
      .then((lu) => {
        if (annule) return;
        setEtat(lu);
        if (lu.fournisseur) setFournisseur(lu.fournisseur);
      })
      .catch((echec) => !annule && setErreur(echec.message));
    return () => {
      annule = true;
    };
  }, []);

  async function connecter() {
    setEnvoi(true);
    setErreur(null);
    setCopie(false);
    try {
      const connexion = await connecterCalendrier(fournisseur);
      setEtat(connexion);
      setAdresse(adresseAbsolue(connexion.adresseFlux));
    } catch (echec) {
      setErreur(echec.message);
    } finally {
      setEnvoi(false);
    }
  }

  async function deconnecter() {
    setEnvoi(true);
    setErreur(null);
    try {
      await deconnecterCalendrier();
      setEtat({ connecte: false });
      setAdresse(null);
    } catch (echec) {
      setErreur(echec.message);
    } finally {
      setEnvoi(false);
    }
  }

  async function copier() {
    try {
      await navigator.clipboard.writeText(adresse);
      setCopie(true);
    } catch {
      setCopie(false);
    }
  }

  if (!etat && !erreur) {
    return <div role="status" aria-label="Chargement du calendrier" className="sta-squelette" style={{ height: 120, borderRadius: 16 }} />;
  }

  return (
    <>
      <style>{STYLES_CALENDRIER}</style>
      <Retour erreur={erreur} />

      {etat && !etat.connecte && (
        <section className="sta-carte" aria-label="Connecter mon calendrier">
          <p className="cal-texte">
            Vos réservations de place s'ajoutent toutes seules à votre agenda professionnel, et s'y mettent à jour si
            vous les annulez. Vous n'avez rien à ressaisir.
          </p>
          <fieldset className="cal-choix">
            <legend>Votre calendrier</legend>
            {FOURNISSEURS.map((f) => (
              <label key={f.code} className={fournisseur === f.code ? "cal-option cal-option--choisie" : "cal-option"}>
                <input type="radio" name="fournisseur" value={f.code} checked={fournisseur === f.code} onChange={() => setFournisseur(f.code)} />
                {f.libelle}
              </label>
            ))}
          </fieldset>
          <button type="button" className="sta-bouton" onClick={connecter} disabled={envoi}>
            {envoi ? "Connexion…" : "Connecter mon calendrier"}
          </button>
        </section>
      )}

      {etat?.connecte && adresse && (
        <section className="sta-carte cal-adresse" aria-label="Adresse de votre calendrier">
          <h2>Dernière étape : ajoutez l'abonnement</h2>
          <a href={lienAbonnement(fournisseur, adresse)} target="_blank" rel="noreferrer" className="sta-bouton">
            Ajouter à {libelleFournisseur(fournisseur)}
          </a>
          <label className="cal-champ">
            <span>Ou copiez cette adresse dans votre calendrier (« S'abonner à un calendrier », « À partir d'une URL »)</span>
            <span className="cal-ligne-copie">
              <input type="text" readOnly value={adresse} onFocus={(e) => e.target.select()} />
              <button type="button" className="sta-bouton sta-bouton--secondaire sta-bouton--compact" onClick={copier}>
                {copie ? "Copiée" : "Copier"}
              </button>
            </span>
          </label>
          <p className="sta-note" style={{ textAlign: "left" }}>
            Gardez cette adresse pour vous : elle donne accès à vos réservations. Elle ne sera plus affichée ; si vous
            la perdez, générez-en une nouvelle (l'ancienne cessera de fonctionner).
          </p>
        </section>
      )}

      {etat?.connecte && (
        <section className="sta-carte" aria-label="Calendrier connecté">
          <div className="sta-lignes">
            <div className="sta-ligne">
              Calendrier <strong>{libelleFournisseur(etat.fournisseur)}</strong>
            </div>
            <div className="sta-ligne">
              Connecté le <strong>{formatDateHeure(etat.connecteLe)}</strong>
            </div>
            <div className="sta-ligne">
              Dernière synchronisation
              <strong>{etat.derniereSynchroLe ? formatDateHeure(etat.derniereSynchroLe) : "En attente de votre calendrier"}</strong>
            </div>
          </div>
          <p className="sta-note" style={{ textAlign: "left" }}>
            Votre calendrier relit vos réservations régulièrement (de quelques minutes à quelques heures selon
            l'application). Google et Outlook lisent l'adresse depuis Internet.
          </p>
          <div className="cal-actions">
            <button type="button" className="sta-bouton sta-bouton--secondaire" onClick={connecter} disabled={envoi}>
              Générer une nouvelle adresse
            </button>
            <button type="button" className="sta-bouton sta-bouton--secondaire" onClick={deconnecter} disabled={envoi}>
              Déconnecter
            </button>
          </div>
        </section>
      )}
    </>
  );
}

const STYLES_CALENDRIER = `
  .cal-texte { margin: 0; font-size: 14px; line-height: 1.5; color: ${theme.ink}; }
  .cal-choix { margin: 0; padding: 0; border: 0; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
  .cal-choix legend { padding: 0; margin-bottom: 8px; font-size: 13px; font-weight: 700; color: ${theme.muted}; }
  .cal-option {
    display: flex; align-items: center; gap: 8px; padding: 12px; border-radius: 12px; cursor: pointer;
    border: 1px solid ${theme.border}; background: ${theme.surface}; font-size: 14px; font-weight: 600; color: ${theme.ink};
  }
  .cal-option--choisie { border-color: ${theme.accent}; box-shadow: inset 0 0 0 1px ${theme.accent}; }
  .cal-option input { accent-color: ${theme.accent}; margin: 0; }
  .cal-adresse h2 { margin: 0; font-size: 16px; font-weight: 800; }
  .cal-champ { display: flex; flex-direction: column; gap: 6px; font-size: 13px; color: ${theme.muted}; }
  .cal-ligne-copie { display: flex; gap: 8px; }
  .cal-ligne-copie input {
    flex: 1; min-width: 0; padding: 10px 12px; border-radius: 10px; border: 1px solid ${theme.borderStrong};
    font-family: ui-monospace, monospace; font-size: 12.5px; color: ${theme.ink}; background: ${theme.surface};
  }
  .cal-actions { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
  @media (max-width: 380px) { .cal-choix, .cal-actions { grid-template-columns: 1fr; } }
`;
