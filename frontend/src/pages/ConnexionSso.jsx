/**
 * Écran : Retour de la connexion par le compte professionnel
 * User Story : US15 – Intégrations SSO / outils pro (SCRUM-30, SCRUM-74)
 * Responsable : Léo Wimart
 *
 * Le fournisseur d'identité de l'organisation renvoie au serveur, qui redirige ici avec un code d'échange à usage
 * unique : /connexion/sso?code=… (le jeton de session n'est jamais dans l'adresse). Ce code est échangé contre une
 * session ordinaire (POST /api/auth/sso/echange), puis l'adresse est nettoyée et l'utilisateur arrive sur son écran
 * d'accueil (la carte pour un conducteur, le tableau de bord pour un agent ou un gestionnaire).
 *
 * Si le code est absent, déjà utilisé ou expiré, l'écran le dit et renvoie vers la connexion classique.
 */
import React, { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { Retour, STYLES_COMPTE } from "../components/Compte";
import { STYLES_STATIONNEMENT } from "../components/Stationnement";
import { echangerCodeSso } from "../session";

export default function ConnexionSso() {
  const navigate = useNavigate();
  const [parametres] = useSearchParams();
  const [erreur, setErreur] = useState(null);
  // Le code est à usage unique : l'échange n'est lancé qu'une fois, même si React rejoue l'effet en développement.
  const echange = useRef(null);

  useEffect(() => {
    const code = parametres.get("code");
    if (!code) {
      setErreur("Le lien de connexion est incomplet.");
      return;
    }
    if (!echange.current) echange.current = echangerCodeSso(code);
    echange.current
      .then(() => navigate("/", { replace: true }))
      .catch((echec) => setErreur(echec.message));
  }, [parametres, navigate]);

  return (
    <div className="cpt-page">
      <style>{STYLES_STATIONNEMENT + STYLES_COMPTE}</style>
      <main className="cpt-colonne" aria-busy={!erreur}>
        <div className="cpt-marque">
          <span className="cpt-logo" aria-hidden="true">
            K
          </span>
          <h1>
            Park &amp; See
            <small>par Les Kaplas</small>
          </h1>
          {!erreur && <p role="status">Connexion avec votre compte professionnel…</p>}
        </div>
        {erreur && (
          <>
            <Retour erreur={erreur} />
            <Link to="/connexion" replace className="sta-bouton">
              Se connecter avec un e-mail et un mot de passe
            </Link>
          </>
        )}
      </main>
    </div>
  );
}
