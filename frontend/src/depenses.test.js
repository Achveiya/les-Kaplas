import assert from "node:assert/strict";
import { test } from "node:test";
import { totalDepense } from "./depenses.js";

test("additionne les paiements validés, pas les refusés", () => {
  const r = totalDepense([{ montant: 2.4, statut: "VALIDE" }, { montant: 1.8 }, { montant: 9, statut: "REFUSE" }]);
  assert.equal(r.total, 4.2);
  assert.equal(r.stationnements, 4.2);
});

test("une réservation utilisée n'est pas comptée deux fois", () => {
  // À l'arrivée, son paiement est déjà dans la liste des paiements.
  const r = totalDepense([{ montant: 2.4, statut: "VALIDE" }], [{ montantPaye: 2.4, stationnementId: 7 }]);
  assert.equal(r.total, 2.4);
});

test("une réservation annulée tard ou expirée compte, une annulation remboursée non", () => {
  const r = totalDepense([], [
    { montantPaye: 3.6, stationnementId: null, montantRembourse: null },
    { montantPaye: 4.8, stationnementId: null, montantRembourse: 4.8 },
  ]);
  assert.equal(r.total, 3.6);
  assert.equal(r.rembourse, 4.8);
});

test("pas d'erreur d'arrondi sur les centimes", () => {
  assert.equal(totalDepense([{ montant: 0.1 }, { montant: 0.2 }]).total, 0.3);
});

test("les amendes payées comptent, pas celles à payer", () => {
  const r = totalDepense([{ montant: 2.4 }], [], [{ montant: 35, statut: "PAYEE" }, { montant: 35, statut: "EMISE" }]);
  assert.equal(r.amendes, 35);
  assert.equal(r.total, 37.4);
});
