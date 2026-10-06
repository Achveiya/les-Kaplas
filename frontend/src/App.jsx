import React, { useEffect } from "react";
import { Routes, Route, Navigate } from "react-router-dom";

import CarteRecherche from "./pages/CarteRecherche";
import FichePlace from "./pages/FichePlace";

// Écrans des autres US (Léo, Guillaume, Achveiya, Daniel) : squelettes commentés
// pour l'instant (voir le commentaire en tête de chaque fichier). Ils sont déjà
// branchés au routeur pour que le parcours complet fonctionne dès qu'ils sont codés.
import Connexion from "./pages/Connexion";
import Inscription from "./pages/Inscription";
import MonCompte from "./pages/MonCompte";
import Paiement from "./pages/Paiement";
import Confirmation from "./pages/Confirmation";
import StationnementActif from "./pages/StationnementActif";
import Prolongation from "./pages/Prolongation";
import ControleVerification from "./pages/ControleVerification";
import ControleResultat from "./pages/ControleResultat";
import PlanParking from "./pages/PlanParking";
import { estInvite, useSession, verifierSession } from "./session";

export default function App() {
  // Au démarrage, la session gardée dans le navigateur est vérifiée auprès du serveur.
  useEffect(() => {
    verifierSession();
  }, []);

  return (
    <Routes>
      <Route path="/" element={<Accueil />} />
      <Route path="/fiche-place/:parkingId" element={<FichePlace />} />

      <Route path="/connexion" element={<Connexion />} />
      <Route path="/inscription" element={<Inscription />} />
      <Route path="/mon-compte" element={<MonCompte />} />
      <Route path="/paiement" element={<Paiement />} />
      <Route path="/confirmation" element={<Confirmation />} />
      <Route path="/stationnement-actif" element={<StationnementActif />} />
      <Route path="/prolongation" element={<Prolongation />} />
      <Route path="/controle-verification" element={<ControleVerification />} />
      <Route path="/controle-resultat" element={<ControleResultat />} />
      <Route path="/plan-parking" element={<PlanParking />} />

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

/**
 * Écran de lancement : la carte pour un conducteur connecté ou qui a choisi « Continuer sans compte »,
 * sinon l'écran de connexion. Les autres écrans restent accessibles sans compte.
 */
function Accueil() {
  const session = useSession();
  return session || estInvite() ? <CarteRecherche /> : <Navigate to="/connexion" replace />;
}
