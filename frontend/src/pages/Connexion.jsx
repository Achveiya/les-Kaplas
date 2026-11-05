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
 * "Continuer sans compte" laisse utiliser l'application sans se connecter : le compte est facultatif,
 * y compris pour payer.
 *
 * Un agent de contrôle connecté arrive sur son écran de contrôle (US10), un conducteur sur la carte.
 *
 * US15 (SCRUM-30) : si le SSO de l'organisation est configuré (GET /api/auth/sso/config), le bouton « Se connecter
 * avec … » envoie vers le fournisseur d'identité. Le formulaire e-mail / mot de passe reste toujours proposé.
 *
 * Le bloc "Mode démonstration" (rappel des e-mails des comptes de test) n'existe qu'en développement :
 * il est absent de l'application compilée pour la production.
 */
import React, { useEffect, useState } from "react";
import { Link, Navigate, useLocation, useNavigate } from "react-router-dom";
import { Champ, ChampMotDePasse, Retour, STYLES_COMPTE, useRetourApresConnexion } from "../components/Compte";
import { STYLES_STATIONNEMENT } from "../components/Stationnement";
import {
  EMAIL_AGENT_DEMO,
  EMAIL_COMPTE_DEMO,
  adresseConnexionSso,
  continuerSansCompte,
  fetchConfigurationSso,
  seConnecter,
  useSession,
} from "../session";

export default function Connexion() {
  const session = useSession();
  const navigate = useNavigate();
  const { state } = useLocation();
  const retour = useRetourApresConnexion();
  const [email, setEmail] = useState("");
  const [motDePasse, setMotDePasse] = useState("");
  const [erreur, setErreur] = useState(null);
  const [envoi, setEnvoi] = useState(false);
  const [sso, setSso] = useState(null);

  // US15 - Le bouton du compte professionnel n'apparaît que si le serveur le propose.
  useEffect(() => {
    let actif = true;
    fetchConfigurationSso().then((configuration) => actif && setSso(configuration.actif ? configuration : null));
    return () => {
      actif = false;
    };
  }, []);

  // Déjà connecté : rien à faire ici.
  if (session && !envoi) return <Navigate to={retour} replace />;

  function connecter(evenement) {
    evenement.preventDefault();
    setEnvoi(true);
    setErreur(null);
    seConnecter({ email, motDePasse })
      .then(() => navigate(retour, { replace: true }))
      .catch((echec) => {
        setErreur(echec.message);
        setEnvoi(false);
      });
  }

  function entrerSansCompte() {
    continuerSansCompte();
    navigate(retour, { replace: true });
  }

  return (
    <div className="cpt-page">
      <style>{STYLES_STATIONNEMENT + STYLES_COMPTE}</style>
      <main className="cpt-colonne">
        <div className="cpt-marque">
          <span className="cpt-logo" aria-hidden="true">
            K
          </span>
          <h1>
            Park &amp; See
            <small>par Les Kaplas</small>
          </h1>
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
          <ChampMotDePasse
            id="mot-de-passe"
            libelle="Mot de passe"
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

        {sso && (
          <a href={adresseConnexionSso()} className="sta-bouton sta-bouton--secondaire">
            Se connecter avec {sso.libelle}
          </a>
        )}

        <button type="button" onClick={entrerSansCompte} className="sta-bouton sta-bouton--secondaire">
          Continuer sans compte
        </button>

        {import.meta.env.DEV && (
          <details className="cpt-demo">
            <summary>Mode démonstration</summary>
            {[
              ["Conducteur", EMAIL_COMPTE_DEMO],
              ["Agent de contrôle", EMAIL_AGENT_DEMO],
            ].map(([profil, adresse]) => (
              <div key={adresse}>
                <span>
                  {profil} : <code>{adresse}</code>
                </span>
                <button
                  type="button"
                  aria-label={`Utiliser le compte ${profil.toLowerCase()}`}
                  onClick={() => {
                    setEmail(adresse);
                    setErreur(null);
                    document.getElementById("mot-de-passe")?.focus();
                  }}
                >
                  Utiliser
                </button>
              </div>
            ))}
            <div>
              <span>Le mot de passe est celui des données de test.</span>
            </div>
          </details>
        )}

        <p className="cpt-pied">
          Pas encore de compte ?{" "}
          <Link to="/inscription" state={state} className="cpt-lien">
            Créer un compte
          </Link>
        </p>
      </main>
    </div>
  );
}
