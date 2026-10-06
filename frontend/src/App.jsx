import React from "react";
import { Routes, Route, Navigate, useLocation, useParams } from "react-router-dom";

import CarteRecherche from "./pages/CarteRecherche";
import InfosParking from "./pages/InfosParking";

// Écrans des autres US (Léo, Guillaume, Achveiya, Daniel) : squelettes commentés
// pour l'instant (voir le commentaire en tête de chaque fichier). Ils sont déjà
// branchés au routeur pour que le parcours complet fonctionne dès qu'ils sont codés.
import Connexion from "./pages/Connexion";
import Paiement from "./pages/Paiement";
import Confirmation from "./pages/Confirmation";
import StationnementActif from "./pages/StationnementActif";
import Prolongation from "./pages/Prolongation";
import ControleVerification from "./pages/ControleVerification";
import ControleResultat from "./pages/ControleResultat";
import ChoisirPlace from "./pages/ChoisirPlace";

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<CarteRecherche />} />
      <Route path="/infos-parking/:parkingId" element={<InfosParking />} />
      {/* Ancienne adresse de la fiche du parking */}
      <Route path="/fiche-place/:parkingId" element={<RedirectionInfosParking />} />

      <Route path="/connexion" element={<Connexion />} />
      <Route path="/paiement" element={<Paiement />} />
      <Route path="/confirmation" element={<Confirmation />} />
      <Route path="/stationnement-actif" element={<StationnementActif />} />
      <Route path="/prolongation" element={<Prolongation />} />
      <Route path="/controle-verification" element={<ControleVerification />} />
      <Route path="/controle-resultat" element={<ControleResultat />} />
      <Route path="/choisir-place" element={<ChoisirPlace />} />
      {/* Ancienne adresse du plan du parking */}
      <Route path="/plan-parking" element={<RedirectionChoisirPlace />} />

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

function RedirectionInfosParking() {
  const { parkingId } = useParams();
  return <Navigate to={`/infos-parking/${parkingId}`} replace />;
}

function RedirectionChoisirPlace() {
  const { search } = useLocation();
  return <Navigate to={`/choisir-place${search}`} replace />;
}
