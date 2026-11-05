import assert from "node:assert/strict";
import { test } from "node:test";
import { destinationApresConnexion } from "./redirection.js";

const conducteur = { role: "CONDUCTEUR" };
const agent = { role: "AGENT" };
const gestionnaire = { role: "GESTIONNAIRE" };

test("un invité renvoyé depuis un écran agent va sur la carte, pas en boucle sur la connexion", () => {
  assert.equal(destinationApresConnexion("/agent", null), "/");
  assert.equal(destinationApresConnexion("/gestionnaire/occupation", null), "/");
  assert.equal(destinationApresConnexion("/mon-compte?vue=reservations", null), "/");
  // Les écrans ouverts aux invités restent accessibles.
  assert.equal(destinationApresConnexion("/choisir-place?parkingId=1", null), "/choisir-place?parkingId=1");
});

test("un conducteur qui se connecte après un agent n'arrive pas sur un écran agent", () => {
  assert.equal(destinationApresConnexion("/agent", conducteur), "/");
  assert.equal(destinationApresConnexion("/controle-resultat?plaque=EF-456-GH", conducteur), "/");
  assert.equal(destinationApresConnexion("/allocations", conducteur), "/");
  // Mais il retrouve bien la réservation qu'il était en train de faire.
  assert.equal(destinationApresConnexion("/reservation?placeId=4", conducteur), "/reservation?placeId=4");
});

test("chaque rôle va sur son accueil quand la page n'est pas pour lui", () => {
  assert.equal(destinationApresConnexion("/mon-compte", agent), "/agent");
  assert.equal(destinationApresConnexion("/gestionnaire/occupation", agent), "/agent");
  assert.equal(destinationApresConnexion("/reservation?placeId=4", gestionnaire), "/gestionnaire/occupation");
  assert.equal(destinationApresConnexion("/agent", gestionnaire), "/agent");
  assert.equal(destinationApresConnexion("/controle-historique", agent), "/controle-historique");
});

test("sans page mémorisée, ou avec une adresse externe, on va sur l'accueil du rôle", () => {
  assert.equal(destinationApresConnexion(undefined, gestionnaire), "/gestionnaire/occupation");
  assert.equal(destinationApresConnexion("//site-piege.example", conducteur), "/");
  assert.equal(destinationApresConnexion("https://site-piege.example", agent), "/agent");
  assert.equal(destinationApresConnexion("/connexion", agent), "/agent");
});
