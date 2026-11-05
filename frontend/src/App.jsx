import React, { useEffect } from "react";
import { Routes, Route, Navigate, useLocation, useParams } from "react-router-dom";

import CarteRecherche from "./pages/CarteRecherche";
import InfosParking from "./pages/InfosParking";

// Écrans des autres US (Léo, Guillaume, Achveiya, Daniel) : squelettes commentés
// pour l'instant (voir le commentaire en tête de chaque fichier). Ils sont déjà
// branchés au routeur pour que le parcours complet fonctionne dès qu'ils sont codés.
import Connexion from "./pages/Connexion";
import ConnexionSso from "./pages/ConnexionSso";
import Inscription from "./pages/Inscription";
import MonCompte from "./pages/MonCompte";
import Paiement from "./pages/Paiement";
import Confirmation from "./pages/Confirmation";
import StationnementActif from "./pages/StationnementActif";
import Prolongation from "./pages/Prolongation";
import Reservation from "./pages/Reservation";
import ReservationDetail from "./pages/ReservationDetail";
import ControleVerification from "./pages/ControleVerification";
import ControleResultat from "./pages/ControleResultat";
import HistoriqueInfractions from "./pages/HistoriqueInfractions";
import AccueilAgent from "./pages/AccueilAgent";
import Verbalisation from "./pages/Verbalisation";
import VerbalisationResultat from "./pages/VerbalisationResultat";
import ChoisirPlace from "./pages/ChoisirPlace";
import AllocationPlaces from "./pages/AllocationPlaces";
import SuiviOccupation from "./pages/SuiviOccupation";
import TableauDeBordAnalytique from "./pages/TableauDeBordAnalytique";
import { peutControler } from "./controle";
import { estInvite, useSession, verifierSession } from "./session";

export default function App() {
  // Au démarrage, la session gardée dans le navigateur est vérifiée auprès du serveur.
  useEffect(() => {
    verifierSession();
  }, []);

  return (
    <Routes>
      <Route path="/" element={<Accueil />} />
      <Route path="/infos-parking/:parkingId" element={<InfosParking />} />
      {/* Ancienne adresse de la fiche du parking */}
      <Route path="/fiche-place/:parkingId" element={<RedirectionInfosParking />} />

      <Route path="/connexion" element={<Connexion />} />
      <Route path="/connexion/sso" element={<ConnexionSso />} />
      <Route path="/inscription" element={<Inscription />} />
      <Route path="/mon-compte" element={<MonCompte />} />
      <Route path="/paiement" element={<Paiement />} />
      <Route path="/confirmation" element={<Confirmation />} />
      <Route path="/stationnement-actif" element={<StationnementActif />} />
      <Route path="/prolongation" element={<Prolongation />} />
      <Route path="/agent" element={<AccueilAgent />} />
      <Route path="/reservation" element={<Reservation />} />
      <Route path="/reservation-detail" element={<ReservationDetail />} />
      <Route path="/controle-verification" element={<ControleVerification />} />
      <Route path="/controle-resultat" element={<ControleResultat />} />
      <Route path="/controle-historique" element={<HistoriqueInfractions />} />
      <Route path="/verbalisation" element={<Verbalisation />} />
      <Route path="/verbalisation-resultat" element={<VerbalisationResultat />} />
      <Route path="/allocations" element={<AllocationPlaces />} />
      <Route path="/statistiques" element={<TableauDeBordAnalytique />} />
      <Route path="/choisir-place" element={<ChoisirPlace />} />
      <Route path="/gestionnaire/occupation" element={<SuiviOccupation />} />
      {/* Ancienne adresse du plan du parking */}
      <Route path="/plan-parking" element={<RedirectionChoisirPlace />} />

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

/**
 * Écran de lancement : la carte pour un conducteur connecté ou qui a choisi « Continuer sans compte »,
 * le tableau de bord pour un agent connecté (US11, AccueilAgent.jsx), sinon l'écran de connexion.
 * Les écrans du conducteur restent accessibles sans compte.
 */
function Accueil() {
  const session = useSession();
  // Le gestionnaire arrive sur ses propres outils (occupation), l'agent sur le contrôle.
  if (session?.utilisateur?.role === "GESTIONNAIRE") return <Navigate to="/gestionnaire/occupation" replace />;
  if (session && peutControler(session.utilisateur)) return <Navigate to="/agent" replace />;
  return session || estInvite() ? <CarteRecherche /> : <Navigate to="/connexion" replace />;
}

function RedirectionInfosParking() {
  const { parkingId } = useParams();
  return <Navigate to={`/infos-parking/${parkingId}`} replace />;
}

function RedirectionChoisirPlace() {
  const { search } = useLocation();
  return <Navigate to={`/choisir-place${search}`} replace />;
}
