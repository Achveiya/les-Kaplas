/**
 * Rubrique « Mes amendes » (Mon compte) : les amendes relevées sur le véhicule du conducteur, et leur paiement en
 * ligne (Stripe en mode test si le serveur a sa clé). Une amende payée affiche sa date de paiement.
 */
import React, { useState } from "react";
import { CARTES_DE_TEST } from "../api";
import { payerAmende } from "../amendes";
import { MOTIFS } from "../infractions";
import { formatEuros } from "./Stationnement";
import { formatDateHeure } from "./Reservation";
import { theme } from "../theme";

const CARTE = CARTES_DE_TEST[0].numero;

export default function MesAmendes({ amendes, erreur, onPayee }) {
  if (erreur) return <p role="alert">{erreur}</p>;
  if (!amendes) return <div className="sta-squelette" style={{ height: 80 }} role="status" aria-label="Chargement des amendes" />;
  if (amendes.length === 0) return <p style={{ color: theme.muted }}>Aucune amende. Bonne route !</p>;
  return (
    <section className="sta-carte" aria-label="Mes amendes">
      {amendes.map((a) => <Amende key={a.id} amende={a} onPayee={onPayee} />)}
      <p className="sta-note" style={{ textAlign: "left" }}>Paiement en mode test : aucun débit réel.</p>
    </section>
  );
}

function Amende({ amende, onPayee }) {
  const [envoi, setEnvoi] = useState(false);
  const [erreur, setErreur] = useState(null);
  const payee = amende.statut === "PAYEE";

  function payer() {
    setEnvoi(true);
    setErreur(null);
    payerAmende(amende.id, "CB", CARTE)
      .then(onPayee)
      .catch((e) => setErreur(e.message))
      .finally(() => setEnvoi(false));
  }

  return (
    <div style={{ padding: "12px 0", borderBottom: `1px solid ${theme.border}`, display: "flex", flexDirection: "column", gap: 6 }}>
      <div style={{ display: "flex", justifyContent: "space-between", gap: 12 }}>
        <strong>{MOTIFS[amende.motif] ?? amende.motif}</strong>
        <strong>{formatEuros(amende.montant)}</strong>
      </div>
      <span style={{ fontSize: 13, color: theme.muted }}>
        {amende.immatriculation} · {amende.parking} · {formatDateHeure(amende.dateInfraction)} · PS-{String(amende.id).padStart(6, "0")}
      </span>
      {payee && <span style={{ fontSize: 13, color: "#15803D", fontWeight: 600 }}>Payée le {formatDateHeure(amende.payeLe)}</span>}
      {amende.statut === "EMISE" && (
        <button type="button" className="sta-bouton sta-bouton--compact" onClick={payer} disabled={envoi} style={{ alignSelf: "flex-start" }}>
          {envoi ? "Paiement…" : `Payer ${formatEuros(amende.montant)} · carte •••• ${CARTE.slice(-4)}`}
        </button>
      )}
      {erreur && <span role="alert" style={{ fontSize: 13, color: "#B91C1C" }}>{erreur}</span>}
    </div>
  );
}
