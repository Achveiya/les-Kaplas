// Total dépensé par le conducteur, pour son historique (« Mon compte »). Module sans React, testé par `npm test`.
//
// - Paiements validés : stationnements, prolongations, et réservations utilisées (à l'arrivée, le paiement fait en
//   réservant devient le reçu du stationnement : il est déjà dans la liste des paiements).
// - Réservations payées mais non utilisées (annulées ou expirées) : montant payé moins le remboursement.
// - Amendes payées en ligne.
// Montants en euros, arrondis au centime.

const centimes = (v) => Math.round(Number(v ?? 0) * 100);

export function totalDepense(paiements = [], reservations = [], amendes = []) {
  const stationnements = paiements
    .filter((p) => (p.statut ?? "VALIDE") === "VALIDE")
    .reduce((somme, p) => somme + centimes(p.montant), 0);
  const nonUtilisees = reservations.filter((r) => r.montantPaye != null && r.stationnementId == null);
  const reservationsPayees = nonUtilisees.reduce((somme, r) => somme + centimes(r.montantPaye), 0);
  const rembourse = nonUtilisees.reduce((somme, r) => somme + centimes(r.montantRembourse), 0);
  const amendesPayees = (amendes ?? []).filter((a) => a.statut === "PAYEE").reduce((somme, a) => somme + centimes(a.montant), 0);
  return {
    total: (stationnements + reservationsPayees - rembourse + amendesPayees) / 100,
    amendes: amendesPayees / 100,
    stationnements: stationnements / 100,
    reservationsNonUtilisees: (reservationsPayees - rembourse) / 100,
    rembourse: rembourse / 100,
  };
}
