/**
 * Écran : Mon compte
 * User Story : US16 – Créer un compte / se connecter (SCRUM-32)
 * Responsable : Mélissa Tefit
 *
 * Le conducteur connecté consulte et modifie son profil (PATCH /api/auth/moi : prénom, nom, e-mail),
 * change son mot de passe en donnant l'ancien (PATCH /api/auth/moi/mot-de-passe) et se déconnecte
 * (POST /api/auth/deconnexion). Sans session, l'écran renvoie à la connexion.
 */
import React, { useState } from "react";
import { Navigate, useNavigate } from "react-router-dom";
import { Champ, Retour, STYLES_COMPTE, initiales } from "../components/Compte";
import { EcranStationnement, EnTeteEcran } from "../components/Stationnement";
import { changerMotDePasse, modifierProfil, seDeconnecter, useSession } from "../session";
import { theme } from "../theme";
import { MOT_DE_PASSE_MIN } from "./Inscription";

export default function MonCompte() {
  const session = useSession();
  const navigate = useNavigate();

  if (!session) return <Navigate to="/connexion" replace />;
  const { utilisateur } = session;

  function deconnecter() {
    seDeconnecter();
    navigate("/connexion", { replace: true });
  }

  return (
    <EcranStationnement>
      <style>{STYLES_COMPTE}</style>
      <EnTeteEcran titre="Mon compte" retour="/" libelleRetour="Retour à la carte" />

      <section className="sta-carte" style={{ flexDirection: "row", alignItems: "center", gap: 14 }}>
        <span style={styles.pastille} aria-hidden="true">
          {initiales(utilisateur)}
        </span>
        <div style={{ minWidth: 0 }}>
          <div style={{ fontSize: 17, fontWeight: 800 }}>
            {utilisateur.prenom} {utilisateur.nom}
          </div>
          <div style={{ fontSize: 13.5, color: theme.muted, overflowWrap: "anywhere" }}>{utilisateur.email}</div>
        </div>
      </section>

      <FormulaireProfil utilisateur={utilisateur} />
      <FormulaireMotDePasse />

      <button type="button" onClick={deconnecter} className="sta-bouton sta-bouton--secondaire">
        Se déconnecter
      </button>
    </EcranStationnement>
  );
}

function FormulaireProfil({ utilisateur }) {
  const [champs, setChamps] = useState({ prenom: utilisateur.prenom, nom: utilisateur.nom, email: utilisateur.email });
  const [retour, setRetour] = useState({});
  const [envoi, setEnvoi] = useState(false);
  const modifier = (cle) => (e) => setChamps((actuels) => ({ ...actuels, [cle]: e.target.value }));

  function enregistrer(evenement) {
    evenement.preventDefault();
    setEnvoi(true);
    setRetour({});
    modifierProfil(champs)
      .then((enregistre) => {
        // Le serveur renvoie les valeurs retenues (espaces retirés, e-mail en minuscules).
        setChamps({ prenom: enregistre.prenom, nom: enregistre.nom, email: enregistre.email });
        setRetour({ succes: "Votre profil est à jour." });
      })
      .catch((echec) => setRetour({ erreur: echec.message }))
      .finally(() => setEnvoi(false));
  }

  return (
    <form onSubmit={enregistrer} className="sta-carte cpt-formulaire" aria-labelledby="titre-profil">
      <h2 id="titre-profil" style={styles.titre}>
        Profil
      </h2>
      <Champ id="prenom" libelle="Prénom" autoComplete="given-name" value={champs.prenom} onChange={modifier("prenom")} required />
      <Champ id="nom" libelle="Nom" autoComplete="family-name" value={champs.nom} onChange={modifier("nom")} required />
      <Champ id="email" libelle="Adresse e-mail" type="email" autoComplete="email" value={champs.email} onChange={modifier("email")} required />
      <Retour {...retour} />
      <button type="submit" disabled={envoi} className="sta-bouton">
        {envoi ? "Enregistrement..." : "Enregistrer"}
      </button>
    </form>
  );
}

function FormulaireMotDePasse() {
  const vide = { ancien: "", nouveau: "", confirmation: "" };
  const [champs, setChamps] = useState(vide);
  const [retour, setRetour] = useState({});
  const [envoi, setEnvoi] = useState(false);
  const modifier = (cle) => (e) => setChamps((actuels) => ({ ...actuels, [cle]: e.target.value }));

  function changer(evenement) {
    evenement.preventDefault();
    if (champs.nouveau !== champs.confirmation) {
      setRetour({ erreur: "Les deux nouveaux mots de passe ne sont pas identiques." });
      return;
    }
    setEnvoi(true);
    setRetour({});
    changerMotDePasse({ ancienMotDePasse: champs.ancien, nouveauMotDePasse: champs.nouveau })
      .then(() => {
        setChamps(vide);
        setRetour({ succes: "Votre mot de passe a été changé." });
      })
      .catch((echec) => setRetour({ erreur: echec.message }))
      .finally(() => setEnvoi(false));
  }

  return (
    <form onSubmit={changer} className="sta-carte cpt-formulaire" aria-labelledby="titre-mot-de-passe">
      <h2 id="titre-mot-de-passe" style={styles.titre}>
        Mot de passe
      </h2>
      <Champ
        id="ancien-mot-de-passe"
        libelle="Mot de passe actuel"
        type="password"
        autoComplete="current-password"
        value={champs.ancien}
        onChange={modifier("ancien")}
        required
      />
      <Champ
        id="nouveau-mot-de-passe"
        libelle="Nouveau mot de passe"
        type="password"
        autoComplete="new-password"
        minLength={MOT_DE_PASSE_MIN}
        aide={`${MOT_DE_PASSE_MIN} caractères au minimum.`}
        value={champs.nouveau}
        onChange={modifier("nouveau")}
        required
      />
      <Champ
        id="confirmation-mot-de-passe"
        libelle="Confirmer le nouveau mot de passe"
        type="password"
        autoComplete="new-password"
        value={champs.confirmation}
        onChange={modifier("confirmation")}
        required
      />
      <Retour {...retour} />
      <button type="submit" disabled={envoi} className="sta-bouton">
        {envoi ? "Changement..." : "Changer le mot de passe"}
      </button>
    </form>
  );
}

const styles = {
  titre: { margin: 0, fontSize: 16, fontWeight: 800 },
  pastille: {
    width: 52,
    height: 52,
    borderRadius: "50%",
    flexShrink: 0,
    display: "flex",
    alignItems: "center",
    justifyContent: "center",
    background: theme.accent,
    color: "#FFFFFF",
    fontSize: 18,
    fontWeight: 800,
  },
};
