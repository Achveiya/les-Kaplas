/**
 * Écran : Créer un compte
 * User Story : US16 – Créer un compte / se connecter (SCRUM-32)
 * Responsable : Mélissa Tefit
 *
 * Le conducteur crée son compte avec son prénom, son nom, son e-mail et un mot de passe
 * (POST /api/auth/inscription). Le compte créé, sa session est ouverte et il arrive sur la carte,
 * ou revient à l'écran d'où il venait (le paiement en cours).
 * Erreurs signalées : e-mail déjà utilisé (409), e-mail ou mot de passe invalide (400).
 */
import React, { useState } from "react";
import { Link, Navigate, useLocation, useNavigate } from "react-router-dom";
import { Champ, ChampMotDePasse, Retour, STYLES_COMPTE, useRetourApresConnexion } from "../components/Compte";
import { STYLES_STATIONNEMENT } from "../components/Stationnement";
import { inscrire, useSession } from "../session";
import { destinationApresConnexion } from "../redirection";

/** Longueur minimale du mot de passe, la même que côté serveur (AuthService.MOT_DE_PASSE_MIN). */
export const MOT_DE_PASSE_MIN = 8;

export default function Inscription() {
  const session = useSession();
  const navigate = useNavigate();
  const { state } = useLocation();
  const retour = useRetourApresConnexion();
  const [champs, setChamps] = useState({ prenom: "", nom: "", email: "", motDePasse: "", confirmation: "" });
  const [erreur, setErreur] = useState(null);
  const [envoi, setEnvoi] = useState(false);

  if (session && !envoi) return <Navigate to={destinationApresConnexion(retour, session.utilisateur)} replace />;

  const modifier = (cle) => (e) => setChamps((actuels) => ({ ...actuels, [cle]: e.target.value }));

  function creer(evenement) {
    evenement.preventDefault();
    if (champs.motDePasse !== champs.confirmation) {
      setErreur("Les deux mots de passe ne sont pas identiques.");
      return;
    }
    setEnvoi(true);
    setErreur(null);
    inscrire(champs)
      // Un compte créé ici est un compte conducteur : jamais renvoyé vers un écran agent.
      .then(() => navigate(destinationApresConnexion(retour, { role: "CONDUCTEUR" }), { replace: true }))
      .catch((echec) => {
        setErreur(echec.message);
        setEnvoi(false);
      });
  }

  return (
    <div className="cpt-page">
      <style>{STYLES_STATIONNEMENT + STYLES_COMPTE}</style>
      <main className="cpt-colonne">
        <div className="cpt-marque">
          <span className="cpt-logo" aria-hidden="true">
            K
          </span>
          <h1>Créer un compte</h1>
          <p>Retrouvez vos paiements Park &amp; See à chaque visite</p>
        </div>

        <form onSubmit={creer} className="cpt-formulaire">
          <Champ id="prenom" libelle="Prénom" autoComplete="given-name" value={champs.prenom} onChange={modifier("prenom")} required />
          <Champ id="nom" libelle="Nom" autoComplete="family-name" value={champs.nom} onChange={modifier("nom")} required />
          <Champ
            id="email"
            libelle="Adresse e-mail"
            type="email"
            autoComplete="email"
            placeholder="vous@exemple.com"
            value={champs.email}
            onChange={modifier("email")}
            required
          />
          <ChampMotDePasse
            id="mot-de-passe"
            libelle="Mot de passe"
            autoComplete="new-password"
            minLength={MOT_DE_PASSE_MIN}
            aide={`${MOT_DE_PASSE_MIN} caractères au minimum.`}
            value={champs.motDePasse}
            onChange={modifier("motDePasse")}
            required
          />
          <ChampMotDePasse
            id="confirmation"
            libelle="Confirmer le mot de passe"
            autoComplete="new-password"
            value={champs.confirmation}
            onChange={modifier("confirmation")}
            required
          />
          <Retour erreur={erreur} />
          <button type="submit" disabled={envoi} className="sta-bouton">
            {envoi ? "Création du compte..." : "Créer mon compte"}
          </button>
        </form>

        <p className="cpt-pied">
          Déjà un compte ?{" "}
          <Link to="/connexion" state={state} className="cpt-lien">
            Se connecter
          </Link>
        </p>
      </main>
    </div>
  );
}
