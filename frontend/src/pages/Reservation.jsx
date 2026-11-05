/**
 * Écran : Réserver une place
 * User Story : US5 – Réserver une place à l'avance (SCRUM-60)
 * Responsable : Mélissa Tefit
 *
 * Ouvert depuis « Choisir une place » par « Réserver cette place » : /reservation?placeId=12.
 * Le conducteur connecté choisit son heure d'arrivée et la durée de son créneau, vérifie le récapitulatif, puis
 * confirme (POST /api/reservations). La réservation confirmée s'ouvre dans ReservationDetail.jsx.
 *
 * Les règles du serveur sont vérifiées ici avant l'envoi, avec un message clair : arrivée entre maintenant et
 * 24 heures plus tard, durée de 30 minutes à 24 heures, une seule réservation en cours par conducteur.
 * Le créneau se paie à la réservation (paiement simulé). L'annulation est remboursée en entier jusqu'à 30 minutes
 * avant l'arrivée ; après, ou si le conducteur ne vient pas, le montant est conservé. À l'arrivée, il n'y a rien à
 * repayer : le stationnement couvre exactement le créneau.
 *
 * Accès : sans session, l'écran renvoie à la connexion puis revient ici ; un compte agent y lit que la
 * réservation est faite pour les conducteurs. Si la session expire pendant la saisie, il renvoie à la connexion.
 */
import React, { useEffect, useRef, useState } from "react";
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { CARTES_DE_TEST, fetchPlace } from "../api";
import { ErreurReservationMessage, STYLES_RESERVATION, formatJourHeure } from "../components/Reservation";
import { BarreAction, EcranStationnement, EnTeteEcran, formatEuros, formatHeure } from "../components/Stationnement";
import { peutControler } from "../controle";
import {
  AVANCE_MAX_HEURES,
  DELAI_ANNULATION_GRATUITE_MIN,
  DELAI_PRESENTATION_MIN,
  erreurCreneau,
  fetchMesReservations,
  heureLocaleIso,
  limitePresentation,
  reservationEnCours,
  reserver,
} from "../reservations";
import { useSession } from "../session";
import { formatDuree } from "./Paiement";

/** Heures d'arrivée proposées, en minutes à partir de maintenant ; "autre" ouvre la saisie d'une heure précise. */
const ARRIVEES = [
  { cle: "0", libelle: "Maintenant", minutes: 0 },
  { cle: "30", libelle: "Dans 30 min", minutes: 30 },
  { cle: "60", libelle: "Dans 1 h", minutes: 60 },
  { cle: "120", libelle: "Dans 2 h", minutes: 120 },
  { cle: "240", libelle: "Dans 4 h", minutes: 240 },
  { cle: "autre", libelle: "Autre heure" },
];
/** Durées proposées, en minutes ; les autres durées sont dans la liste déroulante. */
const DUREES = [30, 60, 120, 240];
const AUTRES_DUREES = [90, 180, 360, 480, 720, 1440];
/** Moyens de paiement du créneau (paiement simulé, aucun débit réel). */
const CARTE_TEST = CARTES_DE_TEST[0].numero;
const MOYENS = [
  { cle: "cb", libelle: `Carte •••• ${CARTE_TEST.slice(-4)}`, moyen: "CB", numeroCarte: CARTE_TEST },
  { cle: "apple", libelle: "Apple Pay", moyen: "APPLE_PAY" },
];
const NOMS_TYPES = { STANDARD: "Place voiture", PMR: "Place PMR", ELECTRIQUE: "Place avec recharge électrique", MOTO: "Place moto" };

/** L'heure donnée, sans les secondes : c'est la précision d'un créneau. */
function aLaMinute(millisecondes) {
  const date = new Date(millisecondes);
  date.setSeconds(0, 0);
  return date;
}

export default function Reservation() {
  const session = useSession();
  const navigate = useNavigate();
  const location = useLocation();
  const [parametres] = useSearchParams();
  const placeId = parametres.get("placeId");

  const [place, setPlace] = useState(null);
  /** La réservation en cours du conducteur, s'il en a déjà une : il ne peut pas en faire une seconde. */
  const [dejaReservee, setDejaReservee] = useState(null);
  const [erreurChargement, setErreurChargement] = useState(null);
  const [essai, setEssai] = useState(0);

  const [arrivee, setArrivee] = useState(ARRIVEES[1].cle);
  const [heurePrecise, setHeurePrecise] = useState("");
  const [duree, setDuree] = useState(String(DUREES[1]));
  const [autreDuree, setAutreDuree] = useState(String(AUTRES_DUREES[0]));
  /** "creneau" : choix du créneau ; "recapitulatif" : vérification avant de confirmer. */
  const [etape, setEtape] = useState("creneau");
  const [moyenCle, setMoyenCle] = useState(MOYENS[0].cle);
  const [erreur, setErreur] = useState(null);
  const [envoi, setEnvoi] = useState(false);
  const erreurRef = useRef(null);
  const titreRecapRef = useRef(null);

  // Heure courante : les créneaux « dans 30 min » avancent avec elle.
  const [maintenant, setMaintenant] = useState(() => Date.now());
  useEffect(() => {
    const minuterie = setInterval(() => setMaintenant(Date.now()), 20_000);
    return () => clearInterval(minuterie);
  }, []);

  const connecte = session != null;
  const conducteur = connecte && !peutControler(session.utilisateur);

  useEffect(() => {
    if (!conducteur || !placeId) return undefined;
    let annule = false;
    setErreurChargement(null);
    Promise.all([fetchPlace(placeId), fetchMesReservations()])
      .then(([placeLue, reservations]) => {
        if (annule) return;
        setPlace(placeLue);
        setDejaReservee(reservationEnCours(reservations) ?? null);
      })
      .catch((echec) => {
        if (annule) return;
        // Une session expirée ferme la session : l'écran renvoie alors de lui-même à la connexion.
        if (echec.code) setErreurChargement({ message: echec.message, reessayer: true });
        // Le serveur a répondu que la place n'existe pas : réessayer ne servirait à rien.
        else if (echec.reponseBackend) setErreurChargement({ message: "Cette place n'existe pas ou n'existe plus." });
        else setErreurChargement({ message: "Cette place n'a pas pu être chargée. Réessayez dans un instant.", reessayer: true });
      });
    return () => {
      annule = true;
    };
  }, [conducteur, placeId, essai]);

  // Le message d'erreur est amené à l'écran dès qu'il apparaît (il peut être hors de vue sur téléphone).
  useEffect(() => {
    if (erreur) erreurRef.current?.scrollIntoView({ behavior: "smooth", block: "center" });
  }, [erreur]);
  useEffect(() => {
    if (etape === "recapitulatif") titreRecapRef.current?.focus();
  }, [etape]);

  if (!connecte) return <Navigate to="/connexion" replace state={{ retour: location.pathname + location.search }} />;

  const plan = place ? `/choisir-place?parkingId=${place.parkingId}` : "/";
  const dureeMinutes = Number(duree === "autre" ? autreDuree : duree);
  // Le créneau demandé : une heure proposée, comptée à partir de maintenant, ou l'heure saisie.
  const choix = ARRIVEES.find((a) => a.cle === arrivee);
  const debut = choix.minutes != null ? aLaMinute(maintenant + choix.minutes * 60_000) : heurePrecise ? new Date(heurePrecise) : null;
  const invalide = erreurCreneau(debut, dureeMinutes, maintenant);
  const fin = debut && !invalide ? new Date(debut.getTime() + dureeMinutes * 60_000) : null;
  const montantEstime = place ? Math.round(place.tarifHoraire * dureeMinutes * 100 / 60) / 100 : null;
  const annulationGratuiteJusqua = debut && !invalide ? new Date(debut.getTime() - DELAI_ANNULATION_GRATUITE_MIN * 60_000) : null;
  // Arrivée dans moins de 30 min : l'annulation n'est déjà plus remboursée, il faut le dire avant de payer.
  const sansRemboursement = annulationGratuiteJusqua != null && annulationGratuiteJusqua <= maintenant;

  function continuer(evenement) {
    evenement.preventDefault();
    if (invalide) {
      setErreur({ message: invalide });
      if (arrivee === "autre") document.getElementById("res-heure")?.focus();
      return;
    }
    setErreur(null);
    setEtape("recapitulatif");
  }

  function confirmer() {
    // Le créneau est revérifié à l'instant de l'envoi : le récapitulatif a pu rester ouvert longtemps.
    const instant = Date.now();
    const debutEnvoye = choix.minutes != null ? aLaMinute(instant + choix.minutes * 60_000) : debut;
    const refus = erreurCreneau(debutEnvoye, dureeMinutes, instant);
    if (refus) {
      setErreur({ message: refus });
      setEtape("creneau");
      return;
    }
    setEnvoi(true);
    setErreur(null);
    const moyen = MOYENS.find((m) => m.cle === moyenCle);
    reserver({ placeId: place.id, debut: debutEnvoye, dureeMinutes, moyen: moyen.moyen, numeroCarte: moyen.numeroCarte })
      .then((reservation) => navigate(`/reservation-detail?id=${reservation.id}`, { replace: true, state: { nouvelle: true } }))
      .catch((echec) => {
        setErreur({ code: echec.code, message: echec.message ?? "La réservation n'a pas pu être enregistrée. Réessayez dans un instant." });
        if (echec.code === "CRENEAU_INVALIDE") setEtape("creneau");
        setEnvoi(false);
      });
  }

  const entete = <EnTeteEcran titre="Réserver une place" retour={plan} libelleRetour="Retour au plan du parking" />;

  if (!conducteur) {
    return (
      <EcranStationnement>
        <style>{STYLES_RESERVATION}</style>
        {entete}
        <section className="sta-carte" role="alert">
          <h2 className="res-titre">Réservation réservée aux conducteurs</h2>
          <p className="res-texte">
            Votre compte est un compte agent : il sert au contrôle des véhicules, pas à la réservation d'une place.
          </p>
          <Link to="/" className="sta-bouton sta-bouton--secondaire">
            Retour à l'accueil
          </Link>
        </section>
      </EcranStationnement>
    );
  }

  return (
    <EcranStationnement>
      <style>{STYLES_RESERVATION}</style>
      {entete}

      {!placeId && (
        <ErreurReservationMessage>
          <strong>Aucune place n'a été choisie.</strong>
          <Link to="/">Choisir un parking sur la carte</Link>
        </ErreurReservationMessage>
      )}
      {placeId && erreurChargement && (
        <ErreurReservationMessage>
          <strong>{erreurChargement.message}</strong>
          {erreurChargement.reessayer ? (
            <button type="button" onClick={() => setEssai((n) => n + 1)}>
              Réessayer
            </button>
          ) : (
            <Link to="/">Choisir un parking sur la carte</Link>
          )}
        </ErreurReservationMessage>
      )}
      {placeId && !erreurChargement && !place && (
        <div role="status" aria-label="Chargement de la place" className="sta-squelette" style={{ height: 320, borderRadius: 16 }} />
      )}

      {place && (
        <section className="sta-carte res-place" aria-label="Place à réserver">
          <span className="res-place-numero" aria-hidden="true">
            {place.numero}
          </span>
          <div>
            <strong>
              Place {place.numero} · {place.parking}
            </strong>
            <span>
              {NOMS_TYPES[place.type] ?? "Place"} · Zone {place.zone} · Niveau {place.niveau}
            </span>
            <span>{formatEuros(place.tarifHoraire)} / h</span>
          </div>
        </section>
      )}

      {place && dejaReservee && (
        <section className="sta-carte" role="alert">
          <h2 className="res-titre">Vous avez déjà une réservation en cours</h2>
          <p className="res-texte">
            Place <strong>{dejaReservee.place}</strong> · {dejaReservee.parking}, {formatJourHeure(dejaReservee.debut, maintenant)}.
            Un conducteur n'a qu'une réservation à la fois : annulez-la pour en faire une autre.
          </p>
          <Link to={`/reservation-detail?id=${dejaReservee.id}`} className="sta-bouton">
            Voir ma réservation
          </Link>
        </section>
      )}

      {place && !dejaReservee && place.statut !== "LIBRE" && !envoi && (
        <section className="sta-carte" role="alert">
          <h2 className="res-titre">Cette place n'est plus disponible</h2>
          <p className="res-texte">Elle vient d'être prise ou réservée par un autre conducteur.</p>
          <Link to={plan} className="sta-bouton">
            Choisir une autre place
          </Link>
        </section>
      )}

      {place && !dejaReservee && (place.statut === "LIBRE" || envoi) && etape === "creneau" && (
        <form onSubmit={continuer} noValidate className="sta-carte" style={{ gap: 22 }}>
          <fieldset className="res-groupe">
            <legend>Quand arrivez-vous ?</legend>
            <div className="res-choix res-choix--arrivee">
              {ARRIVEES.map((option) => (
                <label key={option.cle}>
                  <input
                    type="radio"
                    name="arrivee"
                    value={option.cle}
                    checked={arrivee === option.cle}
                    onChange={() => {
                      setArrivee(option.cle);
                      setErreur(null);
                      // L'heure précise part de l'heure proposée la plus proche de ce qui était choisi.
                      if (option.cle === "autre" && !heurePrecise) setHeurePrecise(heureLocaleIso(aLaMinute(maintenant + 3 * 3_600_000)));
                    }}
                  />
                  <span>{option.libelle}</span>
                </label>
              ))}
            </div>
            {arrivee === "autre" && (
              <div className="res-champ">
                <label htmlFor="res-heure">Jour et heure d'arrivée</label>
                <input
                  id="res-heure"
                  type="datetime-local"
                  value={heurePrecise}
                  min={heureLocaleIso(aLaMinute(maintenant))}
                  max={heureLocaleIso(aLaMinute(maintenant + AVANCE_MAX_HEURES * 3_600_000))}
                  onChange={(e) => {
                    setHeurePrecise(e.target.value);
                    setErreur(null);
                  }}
                  aria-invalid={erreur != null && invalide != null}
                  aria-describedby={erreur ? "res-erreur" : "res-heure-aide"}
                  required
                />
                <small id="res-heure-aide">Au plus {AVANCE_MAX_HEURES} heures à l'avance.</small>
              </div>
            )}
          </fieldset>

          <fieldset className="res-groupe">
            <legend>Pour combien de temps ?</legend>
            <div className="res-choix">
              {DUREES.map((minutes) => (
                <label key={minutes}>
                  <input type="radio" name="duree" value={minutes} checked={duree === String(minutes)} onChange={() => setDuree(String(minutes))} />
                  <span>{formatDuree(minutes)}</span>
                </label>
              ))}
              <label style={{ gridColumn: "1 / -1" }}>
                <input type="radio" name="duree" value="autre" checked={duree === "autre"} onChange={() => setDuree("autre")} />
                <span>Autre durée</span>
              </label>
            </div>
            {duree === "autre" && (
              <div className="res-champ">
                <label htmlFor="res-duree">Durée du créneau</label>
                <select id="res-duree" value={autreDuree} onChange={(e) => setAutreDuree(e.target.value)}>
                  {AUTRES_DUREES.map((minutes) => (
                    <option key={minutes} value={minutes}>
                      {formatDuree(minutes)}
                    </option>
                  ))}
                </select>
              </div>
            )}
          </fieldset>

          {fin && (
            <p className="res-resume" aria-live="polite">
              Arrivée <strong>{formatJourHeure(debut, maintenant)}</strong>, jusqu'à <strong>{formatHeure(fin)}</strong>.
              <br />
              Présentez-vous avant <strong>{formatHeure(limitePresentation(debut))}</strong> : passé ce délai, la place est remise
              à disposition.
            </p>
          )}

          {erreur && (
            <div ref={erreurRef}>
              <ErreurReservationMessage id="res-erreur">
                <strong>{erreur.message}</strong>
                {erreur.code === "PLACE_INDISPONIBLE" && <Link to={plan}>Choisir une autre place</Link>}
                {erreur.code === "RESERVATION_EN_COURS" && <Link to="/mon-compte?vue=reservations">Voir mes réservations</Link>}
              </ErreurReservationMessage>
            </div>
          )}

          <BarreAction>
            <button type="submit" className="sta-bouton">
              {fin ? `Continuer · ${formatEuros(montantEstime)}` : "Continuer"}
            </button>
          </BarreAction>
        </form>
      )}

      {place && !dejaReservee && (place.statut === "LIBRE" || envoi) && etape === "recapitulatif" && (
        <section className="sta-carte sta-apparition" aria-labelledby="res-recap-titre">
          <h2 id="res-recap-titre" className="res-titre" tabIndex={-1} ref={titreRecapRef} style={{ outline: "none" }}>
            Vérifiez votre réservation
          </h2>
          <div className="sta-lignes">
            <div className="sta-ligne">
              Parking <strong>{place.parking}</strong>
            </div>
            <div className="sta-ligne">
              Place
              <strong>
                {place.numero} · Zone {place.zone} · Niveau {place.niveau}
              </strong>
            </div>
            <div className="sta-ligne">
              Arrivée <strong>{formatJourHeure(debut, maintenant)}</strong>
            </div>
            <div className="sta-ligne">
              Fin du créneau
              <strong>
                {formatJourHeure(fin, maintenant)} ({formatDuree(dureeMinutes)})
              </strong>
            </div>
            <div className="sta-ligne">
              À vous présenter avant
              <strong>
                {formatHeure(limitePresentation(debut))} ({DELAI_PRESENTATION_MIN} min après l'arrivée)
              </strong>
            </div>
            <div className="sta-ligne">
              Total <strong>{formatEuros(montantEstime)}</strong>
            </div>
          </div>

          <p className={sansRemboursement ? "res-politique res-politique--non" : "res-politique"}>
            {sansRemboursement
              ? "Arrivée dans moins de 30 min : cette réservation ne sera pas remboursée en cas d'annulation."
              : `Annulation gratuite jusqu'à ${formatJourHeure(annulationGratuiteJusqua, maintenant)}`}
          </p>
          <p className="res-texte" style={{ fontSize: 13.5 }}>
            Vous payez maintenant le créneau entier. À l'arrivée, il n'y a rien à repayer. Sans présentation avant{" "}
            {formatHeure(limitePresentation(debut))}, la place est libérée et le montant n'est pas remboursé.
          </p>

          <fieldset className="res-groupe">
            <legend>Paiement</legend>
            <div className="res-choix">
              {MOYENS.map((m) => (
                <label key={m.cle}>
                  <input type="radio" name="moyen" checked={moyenCle === m.cle} onChange={() => setMoyenCle(m.cle)} />
                  <span>{m.libelle}</span>
                </label>
              ))}
            </div>
          </fieldset>

          {erreur && (
            <div ref={erreurRef}>
              <ErreurReservationMessage id="res-erreur">
                <strong>{erreur.message}</strong>
                {erreur.code === "PLACE_INDISPONIBLE" && <Link to={plan}>Choisir une autre place</Link>}
                {erreur.code === "RESERVATION_EN_COURS" && <Link to="/mon-compte?vue=reservations">Voir mes réservations</Link>}
              </ErreurReservationMessage>
            </div>
          )}

          <BarreAction>
            <p className="sta-note">Paiement simulé : aucun débit réel.</p>
            <button type="button" onClick={confirmer} disabled={envoi} className="sta-bouton">
              {envoi ? "Paiement en cours..." : `Payer et réserver · ${formatEuros(montantEstime)}`}
            </button>
            <button type="button" onClick={() => setEtape("creneau")} disabled={envoi} className="sta-bouton sta-bouton--secondaire">
              Modifier le créneau
            </button>
          </BarreAction>
        </section>
      )}
    </EcranStationnement>
  );
}
