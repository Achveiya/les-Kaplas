/**
 * Écran : Connexion
 * User Story : US16 – Créer un compte / se connecter (SCRUM-32)
 * Responsable : Mélissa Tefit (repris d'Achveiya Appudurai)
 *
 * Maquette de référence : artboard "1. Connexion"
 *
 * Premier écran de l'application. Le conducteur se connecte avec son e-mail et son mot de passe
 * (POST /api/auth/connexion) : la session ouverte est conservée après un rechargement de la page.
 * Le message d'erreur est le même pour un e-mail inconnu et pour un mauvais mot de passe.
 *
 * "Continuer sans compte" laisse utiliser l'application sans se connecter : le parcours de
 * démonstration (carte, plan, paiement, prolongation) ne dépend pas encore du compte.
 */
import React, { useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import { Champ, Retour, STYLES_COMPTE } from "../components/Compte";
import { STYLES_STATIONNEMENT } from "../components/Stationnement";
import { EMAIL_COMPTE_DEMO, continuerSansCompte, seConnecter, useSession } from "../session";

export default function Connexion() {
  const session = useSession();
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [motDePasse, setMotDePasse] = useState("");
  const [erreur, setErreur] = useState(null);
  const [envoi, setEnvoi] = useState(false);

  // Déjà connecté : rien à faire ici.
  if (session && !envoi) return <Navigate to="/" replace />;

  function connecter(evenement) {
    evenement.preventDefault();
    setEnvoi(true);
    setErreur(null);
    seConnecter({ email, motDePasse })
      .then(() => navigate("/", { replace: true }))
      .catch((echec) => {
        setErreur(echec.message);
        setEnvoi(false);
      });
  }

  function entrerSansCompte() {
    continuerSansCompte();
    navigate("/", { replace: true });
  }

  return (
    <div className="cpt-page">
      <style>{STYLES_STATIONNEMENT + STYLES_COMPTE}</style>
      <main className="cpt-colonne">
        <div className="cpt-marque">
          <span className="cpt-logo" aria-hidden="true">
            K
          </span>
          <h1>KAPLAS</h1>
          <p>Trouvez et payez votre stationnement en quelques secondes</p>
        </div>

        <form onSubmit={connecter} className="cpt-formulaire">
          <Champ
            id="email"
            libelle="Adresse e-mail"
            type="email"
            autoComplete="email"
            placeholder="vous@exemple.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
          <Champ
            id="mot-de-passe"
            libelle="Mot de passe"
            type="password"
            autoComplete="current-password"
            value={motDePasse}
            onChange={(e) => setMotDePasse(e.target.value)}
            required
          />
          <Retour erreur={erreur} />
          <button type="submit" disabled={envoi} className="sta-bouton">
            {envoi ? "Connexion..." : "Se connecter"}
          </button>
        </form>

        <div className="cpt-separateur">ou</div>

        <button type="button" onClick={entrerSansCompte} className="sta-bouton sta-bouton--secondaire">
          Continuer sans compte
        </button>

        <details className="cpt-demo">
          <summary>Mode démonstration</summary>
          <div>
            <span>
              Compte de test : <code>{EMAIL_COMPTE_DEMO}</code>
              <br />
              Son mot de passe est celui des données de test.
            </span>
            <button
              type="button"
              onClick={() => {
                setEmail(EMAIL_COMPTE_DEMO);
                setErreur(null);
                document.getElementById("mot-de-passe")?.focus();
              }}
            >
              Utiliser
            </button>
          </div>
        </details>

        <p className="cpt-pied">
          Pas encore de compte ?{" "}
          <Link to="/inscription" className="cpt-lien">
            Créer un compte
          </Link>
        </p>
      </main>
    </div>
  );
}
