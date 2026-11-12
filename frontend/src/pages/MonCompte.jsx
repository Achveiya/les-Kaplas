/**
 * Écran : Mon compte (tableau de bord du conducteur)
 * User Story : US16 – Créer un compte / se connecter (SCRUM-32)
 * Responsable : Mélissa Tefit
 *
 * Maquette de référence : artboard "2. Accueil conducteur"
 *
 * L'accueil du conducteur connecté : "Bonjour, <prénom>", son stationnement en cours s'il en a un,
 * l'accès à la carte ("Trouver une place"), à ses paiements, au plan du parking, à son profil et à son
 * mot de passe, et la déconnexion.
 *
 * Chaque rubrique s'ouvre dans la même page (/mon-compte?vue=reservations, paiements, profil ou mot-de-passe) :
 * - "Mes réservations" (US5) : les réservations du conducteur (GET /api/reservations), en cours, utilisées,
 *   annulées ou expirées ; chacune ouvre son détail (ReservationDetail.jsx). La réservation en cours est aussi
 *   rappelée sur l'accueil, et une réservation expirée sans présentation y est signalée par un bandeau (SCRUM-61) ;
 * - "Mes paiements" : les paiements faits en étant connecté (GET /api/auth/moi/paiements), avec un lien vers
 *   chaque reçu ;
 * - "Mon profil" : prénom, nom, e-mail (PATCH /api/auth/moi) ;
 * - "Mot de passe" : l'ancien est exigé (PATCH /api/auth/moi/mot-de-passe). Un compte créé par la connexion avec le
 *   compte professionnel (US15, SSO) n'a pas de mot de passe : il y définit un « mot de passe de secours », sans
 *   ancien, pour se connecter avec son e-mail si le SSO est indisponible ;
 * - "Calendrier pro" (SCRUM-34) : connecter son calendrier professionnel, où les réservations s'ajoutent seules
 *   (CalendrierPro.jsx).
 *
 * Le stationnement en cours est déduit des paiements du compte : celui dont la fin payée n'est pas passée.
 * Sans session, l'écran renvoie à la connexion.
 */
import React, { useEffect, useState } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router-dom";
import { Champ, ChampMotDePasse, Retour, STYLES_COMPTE, initiales } from "../components/Compte";
import CalendrierPro from "../components/CalendrierPro";
import { AvisExpiration, STYLES_RESERVATION, StatutReservation, formatDateHeure, formatJourHeure } from "../components/Reservation";
import { EcranStationnement, EnTeteEcran, formatEuros } from "../components/Stationnement";
import { peutControler } from "../controle";
import { fetchMesReservations, reservationEnCours } from "../reservations";
import { changerMotDePasse, fetchMesPaiements, modifierProfil, seDeconnecter, useSession, verifierSession } from "../session";
import { totalDepense } from "../depenses";
import { aPayer, fetchMesAmendes } from "../amendes";
import MesAmendes from "../components/MesAmendes";
import { theme } from "../theme";
import { MOT_DE_PASSE_MIN } from "./Inscription";

const ACCUEIL = "/mon-compte";
/** Parking ouvert par "Plan du parking" quand le conducteur n'a pas de stationnement en cours. */
const PARKING_PAR_DEFAUT = 1;

export default function MonCompte() {
  const session = useSession();
  const navigate = useNavigate();
  const [parametres] = useSearchParams();
  const vue = parametres.get("vue");

  /** Les paiements du compte : null pendant le chargement. */
  const [paiements, setPaiements] = useState(null);
  const [erreurPaiements, setErreurPaiements] = useState(null);
  /** Les réservations du compte (US5) : null pendant le chargement ; un compte agent n'en a pas. */
  const [reservations, setReservations] = useState(null);
  const [erreurReservations, setErreurReservations] = useState(null);
  /** Amendes du conducteur (null pendant le chargement). */
  const [amendes, setAmendes] = useState(null);
  const [erreurAmendes, setErreurAmendes] = useState(null);
  const [essaiAmendes, setEssaiAmendes] = useState(0);
  const connecte = session != null;
  const conducteur = connecte && !peutControler(session.utilisateur);

  useEffect(() => {
    if (!conducteur) return undefined;
    let annule = false;
    fetchMesReservations()
      .then((liste) => {
        if (!annule) setReservations(liste);
      })
      .catch((echec) => {
        if (!annule) setErreurReservations(echec.message);
      });
    return () => {
      annule = true;
    };
  }, [conducteur]);

  useEffect(() => {
    if (!conducteur) return undefined;
    let annule = false;
    fetchMesAmendes()
      .then((liste) => !annule && setAmendes(liste))
      .catch((e) => !annule && setErreurAmendes(e.message));
    return () => {
      annule = true;
    };
  }, [conducteur, essaiAmendes]);

  useEffect(() => {
    if (!connecte) return undefined;
    let annule = false;
    fetchMesPaiements()
      .then((liste) => {
        if (!annule) setPaiements(liste);
      })
      .catch((echec) => {
        if (!annule) setErreurPaiements(echec.message);
      });
    return () => {
      annule = true;
    };
  }, [connecte]);

  if (!session) return <Navigate to="/connexion" replace />;
  const { utilisateur } = session;

  function deconnecter() {
    seDeconnecter();
    navigate("/connexion", { replace: true });
  }

  if (vue === "reservations" && conducteur) {
    return (
      <Rubrique titre="Mes réservations">
        <AvisExpiration reservations={reservations} />
        <MesReservations reservations={reservations} erreur={erreurReservations} />
      </Rubrique>
    );
  }
  if (vue === "amendes" && conducteur) {
    return (
      <Rubrique titre="Mes amendes">
        <MesAmendes amendes={amendes} erreur={erreurAmendes} onPayee={() => setEssaiAmendes((n) => n + 1)} />
      </Rubrique>
    );
  }
  if (vue === "paiements") {
    return (
      <Rubrique titre="Mes paiements">
        <MesPaiements paiements={paiements} reservations={reservations} amendes={amendes} erreur={erreurPaiements} />
      </Rubrique>
    );
  }
  if (vue === "profil") {
    return (
      <Rubrique titre="Mon profil">
        <FormulaireProfil utilisateur={utilisateur} />
      </Rubrique>
    );
  }
  if (vue === "calendrier") {
    return (
      <Rubrique titre="Calendrier professionnel">
        <CalendrierPro />
      </Rubrique>
    );
  }
  if (vue === "mot-de-passe") {
    return (
      <Rubrique titre={sansMotDePasse(utilisateur) ? "Mot de passe de secours" : "Mot de passe"}>
        <FormulaireMotDePasse utilisateur={utilisateur} />
      </Rubrique>
    );
  }

  return (
    <EcranStationnement>
      <style>{STYLES_COMPTE + STYLES_ACCUEIL + STYLES_RESERVATION}</style>

      <header className="acc-entete">
        <Link to="/" aria-label="Retour à la carte" className="sta-retour">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke={theme.ink} strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <polyline points="15 18 9 12 15 6" />
          </svg>
        </Link>
        <span className="acc-pastille" aria-hidden="true">
          {initiales(utilisateur)}
        </span>
      </header>

      <div className="acc-bonjour">
        <h1>Bonjour, {utilisateur.prenom}</h1>
        <p>Où vous garez-vous aujourd'hui ?</p>
      </div>

      {conducteur && <AvisExpiration reservations={reservations} />}
      <StationnementEnCours paiements={paiements} />
      {conducteur && <ReservationEnCours reservations={reservations} />}
      {conducteur && aPayer(amendes).length > 0 && (
        <Link to={`${ACCUEIL}?vue=amendes`} className="acc-ligne" style={{ borderBottomColor: "#FECACA" }}>
          <span>
            <strong style={{ color: "#B91C1C" }}>
              {aPayer(amendes).length} amende{aPayer(amendes).length > 1 ? "s" : ""} à payer ·{" "}
              {formatEuros(aPayer(amendes).reduce((s, a) => s + Number(a.montant), 0))}
            </strong>
            <small>Payez en ligne pour éviter une majoration</small>
          </span>
          <Chevron />
        </Link>
      )}

      <Link to="/" className="acc-principal">
        <span className="acc-icone" aria-hidden="true">
          <Icone>
            <circle cx="11" cy="11" r="7" />
            <line x1="20" y1="20" x2="16" y2="16" />
          </Icone>
        </span>
        <span>
          <strong>Trouver une place</strong>
          <small>Voir les places libres autour de vous</small>
        </span>
      </Link>

      {conducteur && (
        <Link to={`${ACCUEIL}?vue=reservations`} className="acc-ligne">
          <span className="acc-icone" aria-hidden="true">
            <Icone>
              <rect x="3.5" y="5" width="17" height="15.5" rx="2.5" />
              <line x1="3.5" y1="10" x2="20.5" y2="10" />
              <line x1="8" y1="3" x2="8" y2="7" />
              <line x1="16" y1="3" x2="16" y2="7" />
            </Icone>
          </span>
          <span>
            <strong>Mes réservations</strong>
            <small>{resumeReservations(reservations, erreurReservations)}</small>
          </span>
          <Chevron />
        </Link>
      )}

      <Link to={`${ACCUEIL}?vue=paiements`} className="acc-ligne">
        <span className="acc-icone" aria-hidden="true">
          <Icone>
            <rect x="3" y="5" width="18" height="14" rx="2.5" />
            <line x1="3" y1="10" x2="21" y2="10" />
            <line x1="7" y1="15" x2="10" y2="15" />
          </Icone>
        </span>
        <span>
          <strong>Mes paiements</strong>
          <small>{resumePaiements(paiements, erreurPaiements, reservations, amendes)}</small>
        </span>
        <Chevron />
      </Link>

      <Link to={`${ACCUEIL}?vue=calendrier`} className="acc-ligne">
        <span className="acc-icone" aria-hidden="true">
          <Icone>
            <rect x="3.5" y="5" width="17" height="15.5" rx="2.5" />
            <line x1="3.5" y1="10" x2="20.5" y2="10" />
            <polyline points="9 15 11 17 15 13" />
          </Icone>
        </span>
        <span>
          <strong>Calendrier professionnel</strong>
          <small>Vos réservations ajoutées à votre agenda, sans double saisie</small>
        </span>
        <Chevron />
      </Link>

      <nav className="acc-tuiles" aria-label="Mon compte">
        <Link to={`/choisir-place?parkingId=${stationnementEnCours(paiements)?.parkingId ?? PARKING_PAR_DEFAUT}`} className="acc-tuile">
          <Icone>
            <polygon points="3 6 9 3 15 6 21 3 21 18 15 21 9 18 3 21" />
            <line x1="9" y1="3" x2="9" y2="18" />
            <line x1="15" y1="6" x2="15" y2="21" />
          </Icone>
          Plan du parking
        </Link>
        <Link to={`${ACCUEIL}?vue=profil`} className="acc-tuile">
          <Icone>
            <circle cx="12" cy="8" r="4" />
            <path d="M4 21c0-4 3.6-6.5 8-6.5s8 2.5 8 6.5" />
          </Icone>
          Mon profil
        </Link>
        <Link to={`${ACCUEIL}?vue=mot-de-passe`} className="acc-tuile">
          <Icone>
            <rect x="4.5" y="10.5" width="15" height="10" rx="2.5" />
            <path d="M8 10.5V7.5a4 4 0 0 1 8 0v3" />
          </Icone>
          {sansMotDePasse(utilisateur) ? "Mot de passe de secours" : "Mot de passe"}
        </Link>
        <button type="button" onClick={deconnecter} className="acc-tuile">
          <Icone>
            <path d="M10 4H6.5A2.5 2.5 0 0 0 4 6.5v11A2.5 2.5 0 0 0 6.5 20H10" />
            <polyline points="15 8 19 12 15 16" />
            <line x1="19" y1="12" x2="9" y2="12" />
          </Icone>
          Se déconnecter
        </button>
      </nav>
    </EcranStationnement>
  );
}

/** Une rubrique du compte, avec le retour à l'accueil du compte. */
function Rubrique({ titre, children }) {
  return (
    <EcranStationnement>
      <style>{STYLES_COMPTE + STYLES_RESERVATION}</style>
      <EnTeteEcran titre={titre} retour={ACCUEIL} libelleRetour="Retour à mon compte" />
      {children}
    </EcranStationnement>
  );
}

/** Le stationnement payé avec ce compte dont la fin n'est pas passée ; le plus récent s'il y en a plusieurs. */
function stationnementEnCours(paiements, maintenant = Date.now()) {
  // Le plus récent : celui que le conducteur vient de payer, pas un ancien qui se termine plus tôt.
  return (paiements ?? [])
    .filter((paiement) => new Date(paiement.finPrevue).getTime() > maintenant)
    .sort((a, b) => new Date(b.datePaiement) - new Date(a.datePaiement))[0];
}

function resumePaiements(paiements, erreur, reservations, amendes) {
  if (erreur) return "Liste indisponible pour le moment";
  if (!paiements) return "Chargement...";
  const { total } = totalDepense(paiements, reservations ?? [], amendes ?? []);
  if (paiements.length === 0 && total === 0) return "Aucun paiement pour le moment";
  return `${paiements.length} paiement${paiements.length > 1 ? "s" : ""} · ${formatEuros(total)} au total`;
}

/** "10 min", "1 h 05" */
function formatReste(millisecondes) {
  const minutes = Math.max(1, Math.ceil(millisecondes / 60_000));
  return minutes < 60 ? `${minutes} min` : `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
}

/** Bandeau du stationnement en cours, vers son suivi ; rien si le conducteur n'en a pas. */
function StationnementEnCours({ paiements }) {
  const [maintenant, setMaintenant] = useState(() => Date.now());
  useEffect(() => {
    const minuterie = setInterval(() => setMaintenant(Date.now()), 30_000);
    return () => clearInterval(minuterie);
  }, []);

  const enCours = stationnementEnCours(paiements, maintenant);
  if (!enCours) return null;
  return (
    <Link to={`/stationnement-actif?stationnementId=${enCours.stationnementId}`} className="acc-en-cours">
      <span className="acc-icone" aria-hidden="true">
        <Icone>
          <circle cx="12" cy="12" r="8.5" />
          <polyline points="12 7.5 12 12 15 14" />
        </Icone>
      </span>
      <span>
        <strong>Stationnement en cours</strong>
        <small>
          Place {enCours.place} · {enCours.parking} · expire dans {formatReste(new Date(enCours.finPrevue).getTime() - maintenant)}
        </small>
      </span>
      <Chevron />
    </Link>
  );
}

function resumeReservations(reservations, erreur) {
  if (erreur) return "Liste indisponible pour le moment";
  if (!reservations) return "Chargement...";
  const active = reservationEnCours(reservations);
  if (active) return new Date(active.debut) > Date.now() ? "1 réservation à venir" : "1 réservation en cours";
  if (reservations.length === 0) return "Réservez une place à l'avance";
  return reservations.length === 1 ? "1 réservation passée" : `${reservations.length} réservations passées`;
}

/** Bandeau de la réservation en cours, vers son détail ; rien si le conducteur n'en a pas. */
function ReservationEnCours({ reservations }) {
  const [maintenant, setMaintenant] = useState(() => Date.now());
  useEffect(() => {
    const minuterie = setInterval(() => setMaintenant(Date.now()), 30_000);
    return () => clearInterval(minuterie);
  }, []);

  const enCours = reservationEnCours(reservations);
  // Limite de présentation passée depuis le chargement : la réservation n'est plus à rappeler.
  if (!enCours || new Date(enCours.limitePresentation).getTime() <= maintenant) return null;
  return (
    <Link to={`/reservation-detail?id=${enCours.id}`} className="acc-en-cours acc-en-cours--reservation">
      <span className="acc-icone" aria-hidden="true">
        <Icone>
          <rect x="3.5" y="5" width="17" height="15.5" rx="2.5" />
          <line x1="3.5" y1="10" x2="20.5" y2="10" />
          <line x1="8" y1="3" x2="8" y2="7" />
          <line x1="16" y1="3" x2="16" y2="7" />
        </Icone>
      </span>
      <span>
        <strong>{new Date(enCours.debut).getTime() > maintenant ? "Réservation à venir" : "Réservation en cours"}</strong>
        <small>
          Place {enCours.place} · {enCours.parking} · {formatJourHeure(enCours.debut, maintenant)}
        </small>
      </span>
      <Chevron />
    </Link>
  );
}

/** Les réservations du conducteur, de la plus récente à la plus ancienne ; chacune ouvre son détail. */
function MesReservations({ reservations, erreur }) {
  return (
    <section className="sta-carte" aria-label="Mes réservations">
      {erreur && <Retour erreur={`Vos réservations n'ont pas pu être chargées. ${erreur}`} />}
      {!erreur && !reservations && <div role="status" aria-label="Chargement des réservations" className="sta-squelette" style={{ height: 64, borderRadius: 12 }} />}
      {reservations?.length === 0 && (
        <>
          <p style={{ margin: 0, fontSize: 14, lineHeight: 1.45, color: theme.muted }}>
            Aucune réservation pour le moment. Choisissez une place libre sur le plan d'un parking, puis « Réserver cette
            place ».
          </p>
          <Link to="/" className="sta-bouton">
            Trouver une place
          </Link>
        </>
      )}
      {reservations?.length > 0 && (
        <ul className="res-liste">
          {reservations.map((reservation) => (
            <li key={reservation.id}>
              <Link to={`/reservation-detail?id=${reservation.id}`}>
                <span>
                  <strong>
                    Place {reservation.place} · {reservation.parking}
                  </strong>
                  <small>
                    {formatDateHeure(reservation.debut)} · {reservation.reference}
                  </small>
                </span>
                <StatutReservation statut={reservation.statut} debut={reservation.debut} />
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function Icone({ children }) {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      {children}
    </svg>
  );
}

function Chevron() {
  return (
    <svg className="acc-chevron" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <polyline points="9 6 15 12 9 18" />
    </svg>
  );
}

const formatDatePaiement = new Intl.DateTimeFormat("fr-FR", { day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit" });

/** Les paiements rattachés au compte, du plus récent au plus ancien ; chacun ouvre son reçu. */
function MesPaiements({ paiements, reservations, amendes, erreur }) {
  const depenses = paiements ? totalDepense(paiements, reservations ?? [], amendes ?? []) : null;
  return (
    <section className="sta-carte" aria-label="Mes paiements">
      {depenses && (
        <div className="sta-lignes" aria-label="Total dépensé">
          <div className="sta-ligne">
            Total dépensé <strong style={{ fontSize: 20 }}>{formatEuros(depenses.total)}</strong>
          </div>
          <div className="sta-ligne">
            Stationnements <strong>{formatEuros(depenses.stationnements)}</strong>
          </div>
          {depenses.reservationsNonUtilisees > 0 && (
            <div className="sta-ligne">
              Réservations non utilisées <strong>{formatEuros(depenses.reservationsNonUtilisees)}</strong>
            </div>
          )}
          {depenses.amendes > 0 && (
            <div className="sta-ligne">
              Amendes payées <strong>{formatEuros(depenses.amendes)}</strong>
            </div>
          )}
          {depenses.rembourse > 0 && (
            <div className="sta-ligne">
              Remboursé (déjà déduit) <strong>{formatEuros(depenses.rembourse)}</strong>
            </div>
          )}
        </div>
      )}
      {erreur && <Retour erreur={`Vos paiements n'ont pas pu être chargés. ${erreur}`} />}
      {!erreur && !paiements && <div role="status" aria-label="Chargement des paiements" className="sta-squelette" style={{ height: 64, borderRadius: 12 }} />}
      {paiements?.length === 0 && (
        <p style={{ margin: 0, fontSize: 14, lineHeight: 1.45, color: theme.muted }}>
          Aucun paiement pour le moment. Les stationnements payés en étant connecté apparaîtront ici.
        </p>
      )}
      {paiements?.length > 0 && (
        <ul className="cpt-paiements">
          {paiements.map((paiement) => (
            <li key={paiement.id}>
              <Link to={`/confirmation?paiementId=${paiement.id}`}>
                <span>
                  <strong>{paiement.type === "PROLONGATION" ? "Prolongation" : "Stationnement"} · {paiement.parking}</strong>
                  <small>
                    {formatDatePaiement.format(new Date(paiement.datePaiement))} · {paiement.referenceTransaction ?? "sans référence"}
                  </small>
                </span>
                <strong className="cpt-montant">{formatEuros(paiement.montant)}</strong>
              </Link>
            </li>
          ))}
        </ul>
      )}
      <p className="sta-note" style={{ textAlign: "left" }}>
        Paiements simulés : aucun débit réel.
      </p>
    </section>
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
    <form onSubmit={enregistrer} className="sta-carte cpt-formulaire" aria-label="Mon profil">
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

/** US15 - Compte créé par SSO, sans mot de passe pour l'instant. */
function sansMotDePasse(utilisateur) {
  return utilisateur.motDePasseDefini === false;
}

function FormulaireMotDePasse({ utilisateur }) {
  const premier = sansMotDePasse(utilisateur);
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
    changerMotDePasse({ ancienMotDePasse: premier ? undefined : champs.ancien, nouveauMotDePasse: champs.nouveau })
      .then(() => {
        setChamps(vide);
        setRetour({
          succes: premier
            ? "Votre mot de passe de secours est enregistré : vous pourrez vous connecter avec votre e-mail si la connexion par votre compte professionnel est indisponible."
            : "Votre mot de passe a été changé.",
        });
        // Le compte a désormais un mot de passe : le profil gardé dans le navigateur est relu.
        if (premier) verifierSession();
      })
      .catch((echec) => setRetour({ erreur: echec.message }))
      .finally(() => setEnvoi(false));
  }

  return (
    <form
      onSubmit={changer}
      className="sta-carte cpt-formulaire"
      aria-label={premier ? "Définir un mot de passe de secours" : "Changer le mot de passe"}
    >
      {premier ? (
        <p className="cpt-aide-secours">
          Vous vous connectez avec votre compte professionnel. Définissez un mot de passe pour pouvoir aussi vous
          connecter avec votre e-mail, si ce service est indisponible.
        </p>
      ) : (
        <ChampMotDePasse
          id="ancien-mot-de-passe"
          libelle="Mot de passe actuel"
          autoComplete="current-password"
          value={champs.ancien}
          onChange={modifier("ancien")}
          required
        />
      )}
      <ChampMotDePasse
        id="nouveau-mot-de-passe"
        libelle="Nouveau mot de passe"
        autoComplete="new-password"
        minLength={MOT_DE_PASSE_MIN}
        aide={`${MOT_DE_PASSE_MIN} caractères au minimum.`}
        value={champs.nouveau}
        onChange={modifier("nouveau")}
        required
      />
      <ChampMotDePasse
        id="confirmation-mot-de-passe"
        libelle="Confirmer le nouveau mot de passe"
        autoComplete="new-password"
        value={champs.confirmation}
        onChange={modifier("confirmation")}
        required
      />
      <Retour {...retour} />
      <button type="submit" disabled={envoi} className="sta-bouton">
        {envoi ? (premier ? "Enregistrement..." : "Changement...") : premier ? "Définir le mot de passe" : "Changer le mot de passe"}
      </button>
    </form>
  );
}

/** Accueil du compte : les survols, le focus clavier et les tailles selon l'écran ne s'écrivent pas en styles en ligne. */
const STYLES_ACCUEIL = `
  .acc-entete { display: flex; align-items: center; justify-content: space-between; }
  .acc-pastille {
    width: 44px; height: 44px; border-radius: 50%; display: flex; align-items: center; justify-content: center;
    background: ${theme.accent}; color: #FFFFFF; font-size: 15px; font-weight: 800;
  }
  .acc-bonjour { margin: 4px 0 6px; }
  .acc-bonjour h1 { margin: 0; font-size: 24px; font-weight: 800; letter-spacing: -0.01em; overflow-wrap: anywhere; }
  .acc-bonjour p { margin: 4px 0 0; font-size: 14.5px; color: ${theme.muted}; }

  .acc-en-cours, .acc-principal, .acc-ligne {
    display: flex; align-items: center; gap: 14px; border-radius: 16px; text-decoration: none;
    transition: transform 0.12s ease, box-shadow 0.15s ease, border-color 0.15s ease;
  }
  .acc-en-cours > span:nth-child(2), .acc-principal > span:nth-child(2), .acc-ligne > span:nth-child(2) { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
  .acc-en-cours strong, .acc-ligne strong { font-size: 15px; font-weight: 700; }
  .acc-en-cours small, .acc-principal small, .acc-ligne small { font-size: 13px; line-height: 1.35; }
  .acc-icone { flex-shrink: 0; display: flex; align-items: center; justify-content: center; border-radius: 12px; }
  .acc-chevron { flex-shrink: 0; }

  .acc-en-cours { padding: 16px; background: ${theme.ink}; color: #FFFFFF; }
  .acc-en-cours small { color: #C9D0DA; }
  .acc-en-cours--reservation { background: #174EA6; }
  .acc-en-cours--reservation small { color: #DCE8FB; }
  .acc-en-cours .acc-icone { width: 40px; height: 40px; background: rgba(255, 255, 255, 0.14); }

  .acc-principal { padding: 22px 20px; background: ${theme.accent}; color: #FFFFFF; box-shadow: 0 6px 16px rgba(29, 111, 224, 0.22); }
  .acc-principal strong { font-size: 18px; font-weight: 800; }
  .acc-principal small { color: #E4EEFC; }
  .acc-principal .acc-icone { width: 48px; height: 48px; background: rgba(255, 255, 255, 0.18); }

  .acc-ligne { padding: 16px; background: ${theme.surface}; border: 1px solid ${theme.border}; color: ${theme.ink}; }
  .acc-ligne small { color: ${theme.muted}; }
  .acc-ligne .acc-icone { width: 44px; height: 44px; background: #E8F0FD; color: ${theme.accent}; }
  .acc-ligne .acc-chevron { color: ${theme.mutedLight}; }

  .acc-tuiles { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
  .acc-tuile {
    display: flex; flex-direction: column; align-items: flex-start; gap: 12px; min-height: 92px; padding: 16px; box-sizing: border-box;
    border-radius: 16px; background: ${theme.surface}; border: 1px solid ${theme.border}; color: ${theme.ink};
    font-family: inherit; font-size: 14.5px; font-weight: 700; line-height: 1.2; text-align: left; text-decoration: none; cursor: pointer;
    transition: transform 0.12s ease, box-shadow 0.15s ease, border-color 0.15s ease;
  }
  .acc-en-cours:focus-visible, .acc-principal:focus-visible, .acc-ligne:focus-visible, .acc-tuile:focus-visible {
    outline: 3px solid ${theme.ink}; outline-offset: 3px;
  }
  .acc-en-cours:focus-visible { outline-color: ${theme.accent}; }
  @media (hover: hover) {
    .acc-ligne:hover, .acc-tuile:hover { border-color: ${theme.borderStrong}; box-shadow: 0 4px 12px rgba(18, 21, 28, 0.06); }
    .acc-en-cours:hover, .acc-principal:hover { transform: translateY(-1px); }
  }
  @media (min-width: 900px) {
    .acc-bonjour h1 { font-size: 28px; }
    .acc-tuile { min-height: 104px; padding: 18px; }
  }
  /* Version sobre : pas d'icône décorative devant chaque ligne ; les tuiles deviennent une simple liste de liens. */
  .acc-ligne .acc-icone, .acc-principal .acc-icone, .acc-tuile svg { display: none; }
  .acc-ligne { padding: 14px 0; border: 0; border-bottom: 1px solid ${theme.border}; border-radius: 0; background: none; }
  .acc-ligne + .acc-ligne { margin-top: -12px; }
  .acc-principal { box-shadow: none; padding: 18px 20px; }
  .acc-tuiles { grid-template-columns: 1fr 1fr; gap: 0 16px; }
  .acc-tuile { min-height: 0; padding: 12px 0; border: 0; border-bottom: 1px solid ${theme.border}; border-radius: 0; background: none; font-weight: 500; }
  @media (hover: hover) { .acc-ligne:hover, .acc-tuile:hover { box-shadow: none; border-color: ${theme.borderStrong}; } }
  @media (prefers-reduced-motion: reduce) {
    .acc-en-cours, .acc-principal, .acc-ligne, .acc-tuile { transition: none; }
    .acc-en-cours:hover, .acc-principal:hover { transform: none; }
  }
`;
