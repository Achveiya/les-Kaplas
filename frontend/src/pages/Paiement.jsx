/**
 * Écran : Paiement du stationnement
 * User Story : US2 – Payer le stationnement depuis l'application
 * Responsable : Mélissa Tefit (repris de Léo Wimart)
 *
 * Maquette de référence : artboard "5. Paiement (US2)"
 *
 * Le paiement est une SIMULATION : aucun prestataire n'est appelé et rien n'est débité.
 *
 * Deux usages, selon l'adresse :
 * - /paiement?placeId=12 : payer et démarrer le stationnement de la place choisie ;
 * - /paiement?stationnementId=3&duree=30 : payer la prolongation d'un stationnement en cours (US4 / US17).
 *
 * Pour une place, l'écran affiche le récapitulatif
 * (GET /api/places/{id} : parking, place, tarif), laisse choisir la durée et le moyen de paiement,
 * puis paie avec POST /api/paiements { placeId, dureeMinutes, moyen, numeroCarte }.
 *
 * Ce contrat remplace celui prévu au départ ({ stationnementId, moyen, montant }) : au moment de payer
 * le stationnement n'existe pas encore, et le montant est calculé par le serveur (tarif horaire x durée)
 * pour ne pas dépendre de ce qu'envoie le navigateur. Le paiement accepté crée le stationnement.
 *
 * Pour une prolongation, le récapitulatif vient du stationnement (GET /api/stationnements/{id}) et le paiement
 * envoie { stationnementId, ... } : s'il est accepté, la fin du stationnement est repoussée de la durée payée.
 *
 * Réponses : 201 accepté -> écran "Paiement validé" (Confirmation.jsx) ; 402 refusé, avec le motif ;
 * 503 erreur technique ; 409 place déjà prise ou stationnement terminé. Dans ces trois cas rien n'est
 * enregistré ni débité.
 *
 * COMPTE (US16, SCRUM-32) : le compte est facultatif. Si le conducteur est connecté, l'étape "Compte" affiche
 * "Connecté en tant que <prénom>", son jeton est joint au paiement, et le paiement comme le stationnement sont
 * rattachés à son compte. Sinon l'étape affiche "Paiement sans compte" et le paiement se fait comme avant.
 * Si la session a expiré (401), rien n'est payé : le conducteur se reconnecte ou paie sans compte.
 *
 * RÉSERVATION (US5) : une place "réservée" ne se paie que par le conducteur qui l'a réservée, tant que sa
 * réservation est en cours (GET /api/reservations). L'écran le rappelle alors au-dessus du récapitulatif ; payer,
 * c'est se présenter : la réservation est utilisée. Pour tout autre conducteur, la place n'est pas libre.
 *
 * DONNÉES DE TEST :
 * - le véhicule : tous les stationnements sont enregistrés pour le véhicule de test (AB-123-CD), affiché en
 *   lecture seule dans l'étape "Véhicule". Il deviendra celui du conducteur connecté ;
 * - la carte proposée par défaut, "Carte de test •••• 4242" : c'est la carte de test acceptée, pas une carte
 *   mémorisée. Elle laissera la place au moyen de paiement enregistré du conducteur connecté.
 * Les cartes de test sont rappelées dans le bloc "Mode démonstration", replié par défaut.
 */
import React, { useEffect, useRef, useState } from "react";
import { Link, useLocation, useNavigate, useSearchParams } from "react-router-dom";
import { CARTES_DE_TEST, fetchPlace, fetchStationnement, payerStationnement } from "../api";
import BandeauDemo from "../components/BandeauDemo";
import { BarreAction, EcranStationnement, EnTeteEcran, formatEuros } from "../components/Stationnement";
import { fetchMesReservations, reservationEnCours } from "../reservations";
import { useSession } from "../session";
import { theme } from "../theme";

/** Durées proposées, en minutes, pour un nouveau stationnement et pour une prolongation, avec la durée par défaut. */
const DUREES_MIN = [30, 60, 120, 180];
const DUREE_PAR_DEFAUT_MIN = 60;
const DUREES_PROLONGATION_MIN = [15, 30, 60];
const DUREE_PROLONGATION_PAR_DEFAUT_MIN = 30;
/** Véhicule de test, utilisé par le backend pour tous les stationnements tant que les comptes n'ont pas leurs véhicules. */
const VEHICULE_TEST = "AB-123-CD";
/** Délai de l'alerte avant expiration (le même que SEUIL_ALERTE_MIN de StationnementActif.jsx). */
const MINUTES_ALERTE = 10;
/** Carte proposée par défaut : la carte de test acceptée (donnée de test, voir l'en-tête). */
const CARTE_ENREGISTREE = CARTES_DE_TEST[0].numero;

const MOYENS = [
  { cle: "carte-enregistree", libelle: `Carte de test •••• ${CARTE_ENREGISTREE.slice(-4)}`, moyen: "CB" },
  { cle: "autre-carte", libelle: "Autre carte", moyen: "CB" },
];

const NOMS_TYPES = { STANDARD: "Place voiture", PMR: "Place PMR", ELECTRIQUE: "Place avec recharge électrique", MOTO: "Place moto" };
const formatDateHeureFr = new Intl.DateTimeFormat("fr-FR", {
  weekday: "long",
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
});

/** "lundi 05/10/2026 18:15" */
function formatDateHeure(date) {
  return formatDateHeureFr.format(new Date(date)).replace(" à ", " ");
}

const MESSAGES_ERREUR = {
  REFUSE: {
    titre: "Paiement refusé",
    suite: "Aucun montant n'a été débité. Choisissez un autre moyen de paiement ou ajoutez une autre carte.",
  },
  ERREUR_TECHNIQUE: {
    titre: "Erreur technique",
    texte: "Le paiement n'a pas pu être traité.",
    suite: "Aucun montant n'a été débité. Utilisez un autre moyen de paiement.",
  },
  PLACE_PRISE: {
    titre: "Place déjà prise",
    texte: "Cette place vient d'être prise par un autre conducteur.",
    suite: "Aucun montant n'a été débité. Choisissez une autre place sur le plan.",
  },
  STATIONNEMENT_TERMINE: {
    titre: "Stationnement terminé",
    texte: "Ce stationnement est arrivé à sa fin : il ne peut plus être prolongé.",
    suite: "Aucun montant n'a été débité.",
  },
  SESSION_EXPIREE: {
    titre: "Session expirée",
    texte: "Votre session a expiré : le paiement n'a pas été envoyé.",
    suite: "Aucun montant n'a été débité. Reconnectez-vous, ou confirmez à nouveau pour payer sans compte.",
  },
  INVALIDE: { titre: "Paiement impossible", texte: "La demande de paiement n'a pas pu être envoyée.", suite: "Aucun montant n'a été débité." },
};

export default function Paiement() {
  const [parametres] = useSearchParams();
  const placeId = parametres.get("placeId");
  /** Prolongation : le stationnement à prolonger, à la place d'une place à payer. */
  const stationnementId = parametres.get("stationnementId");
  const estProlongation = stationnementId != null;
  const durees = estProlongation ? DUREES_PROLONGATION_MIN : DUREES_MIN;
  const dureeDemandee = Number(parametres.get("duree"));
  const navigate = useNavigate();
  const location = useLocation();
  /** Le conducteur connecté, ou null pour un paiement sans compte. */
  const utilisateur = useSession()?.utilisateur ?? null;
  const connecte = utilisateur != null;
  /** Pour revenir à ce paiement après s'être connecté. */
  const versConnexion = { retour: location.pathname + location.search };

  /** Ce qui est payé : la place choisie, ou la place du stationnement à prolonger (avec finActuelle). */
  const [place, setPlace] = useState(null);
  const [erreurChargement, setErreurChargement] = useState(null);
  const [dureeMinutes, setDureeMinutes] = useState(
    durees.includes(dureeDemandee) ? dureeDemandee : estProlongation ? DUREE_PROLONGATION_PAR_DEFAUT_MIN : DUREE_PAR_DEFAUT_MIN
  );
  const [moyenCle, setMoyenCle] = useState(MOYENS[0].cle);
  const [autreCarte, setAutreCarte] = useState("");
  const [envoi, setEnvoi] = useState(false);
  const [erreur, setErreur] = useState(null);
  const erreurRef = useRef(null);
  // Heure courante, pour afficher le début et la fin du stationnement s'il est payé maintenant.
  const [maintenant, setMaintenant] = useState(() => Date.now());
  useEffect(() => {
    const minuterie = setInterval(() => setMaintenant(Date.now()), 30_000);
    return () => clearInterval(minuterie);
  }, []);

  useEffect(() => {
    if (!placeId && !estProlongation) {
      setErreurChargement("Aucune place n'a été choisie.");
      return;
    }
    let annule = false;
    const chargement = estProlongation
      ? fetchStationnement(stationnementId).then((st) => ({
          numero: st.place,
          zone: st.zone,
          niveau: st.niveau,
          parkingId: st.parkingId,
          parking: st.parking,
          adresse: st.adresse,
          tarifHoraire: st.tarifHoraire,
          // Une prolongation n'est possible que tant que le stationnement est en cours.
          payable: st.statut === "EN_COURS",
          finActuelle: st.finPrevue,
        }))
      : fetchPlace(placeId).then(async (pl) => {
          if (pl.statut !== "RESERVEE" || !connecte) return { ...pl, payable: pl.statut === "LIBRE" };
          // Place réservée : payable seulement si la réservation en cours du conducteur porte sur elle.
          const reservation = reservationEnCours(await fetchMesReservations().catch(() => []));
          const pourMoi = reservation != null && String(reservation.placeId) === String(pl.id);
          return { ...pl, payable: pourMoi, reservation: pourMoi ? reservation : null };
        });
    chargement
      .then((data) => {
        if (!annule) setPlace(data);
      })
      .catch(() => {
        if (!annule) setErreurChargement(estProlongation ? "Impossible de charger ce stationnement." : "Impossible de charger cette place.");
      });
    return () => {
      annule = true;
    };
  }, [placeId, stationnementId, estProlongation, connecte]);

  // Le message d'erreur est amené à l'écran dès qu'il apparaît (il peut être hors de vue sur téléphone).
  useEffect(() => {
    if (erreur) erreurRef.current?.scrollIntoView({ behavior: "smooth", block: "center" });
  }, [erreur]);

  const moyenChoisi = MOYENS.find((m) => m.cle === moyenCle);
  const montant = place ? (place.tarifHoraire * dureeMinutes) / 60 : null;
  const plan = place ? `/choisir-place?parkingId=${place.parkingId}` : "/";
  const retour = estProlongation ? `/prolongation?stationnementId=${stationnementId}` : plan;
  // Période payée : à partir de maintenant, ou à partir de la fin actuelle pour une prolongation.
  const debutPeriode = estProlongation && place ? new Date(place.finActuelle).getTime() : maintenant;

  function choisirMoyen(cle) {
    setMoyenCle(cle);
    setErreur(null);
  }

  function utiliserCarteDeTest(numero) {
    setAutreCarte(numero);
    choisirMoyen("autre-carte");
  }

  function confirmer(evenement) {
    evenement.preventDefault();
    setEnvoi(true);
    setErreur(null);
    payerStationnement({
      ...(estProlongation ? { stationnementId: Number(stationnementId) } : { placeId: place.id }),
      dureeMinutes,
      moyen: moyenChoisi.moyen,
      numeroCarte: moyenCle === "carte-enregistree" ? CARTE_ENREGISTREE : moyenCle === "autre-carte" ? autreCarte : undefined,
    })
      .then((paiement) => navigate(`/confirmation?paiementId=${paiement.id}`, { replace: true }))
      .catch((echec) => {
        const modele = MESSAGES_ERREUR[echec.type] ?? MESSAGES_ERREUR.INVALIDE;
        // Pour un refus, le texte est le motif renvoyé par le serveur.
        setErreur({ ...modele, type: echec.type, texte: modele.texte ?? echec.message });
        setEnvoi(false);
      });
  }

  return (
    <EcranStationnement large>
      <style>{STYLES_PAIEMENT}</style>
      <EnTeteEcran
        titre="Paiement"
        retour={retour}
        libelleRetour={estProlongation ? "Retour au choix de la durée" : "Retour au choix de la place"}
      />

      <BandeauDemo />

      {erreurChargement && (
        <div role="alert" className="pai-alerte">
          <strong>{erreurChargement}</strong>
          <Link to="/">Retour à la carte</Link>
        </div>
      )}
      {!erreurChargement && !place && (
        <div role="status" aria-label="Chargement du paiement" className="sta-squelette" style={{ height: 360, borderRadius: 16 }} />
      )}

      {place && !place.payable && !envoi && (
        <section role="alert" className="sta-carte" style={{ alignItems: "center", textAlign: "center", padding: "26px 18px" }}>
          <div style={{ fontSize: 18, fontWeight: 800 }}>
            {estProlongation ? "Ce stationnement est terminé" : "Cette place n'est plus libre"}
          </div>
          <div style={{ fontSize: 14, color: theme.muted, lineHeight: 1.45 }}>
            {estProlongation
              ? "Il ne peut plus être prolongé. Aucun montant n'a été débité."
              : `La place ${place.numero} du ${place.parking} a été prise entre-temps. Aucun montant n'a été débité.`}
          </div>
          <Link to={plan} className="sta-bouton sta-bouton--secondaire sta-bouton--compact">
            {estProlongation ? "Choisir une nouvelle place" : "Retour au plan du parking"}
          </Link>
        </section>
      )}

      {place && (place.payable || envoi) && (
        <form onSubmit={confirmer} className="pai-formulaire">
          {/* Récapitulatif : le parking, la place et le détail du prix */}
          <section className="sta-carte pai-recap" aria-label="Récapitulatif du stationnement">
            <div className="pai-parking">
              <span className="pai-pastille" aria-hidden="true">
                P
              </span>
              <div style={{ minWidth: 0 }}>
                <div className="pai-parking-nom">{place.parking}</div>
                <div className="pai-parking-adresse">{place.adresse}</div>
              </div>
            </div>

            <ul className="pai-atouts">
              <li>
                <VoitureIcon />
                {estProlongation ? "Prolongation du stationnement en cours" : NOMS_TYPES[place.type] ?? place.type}
              </li>
              <li>
                <RepereIcon />
                Place {place.numero} · Zone {place.zone} · Niveau {place.niveau}
              </li>
              {place.reservation && (
                <li>
                  <CadenasIcon />
                  Place réservée pour vous · {place.reservation.reference}
                </li>
              )}
            </ul>

            <div>
              <h2 className="pai-titre">Détails du prix</h2>
              <dl className="pai-prix">
                <div>
                  <dt>{estProlongation ? "Fin actuelle" : "Début"}</dt>
                  <dd>{formatDateHeure(debutPeriode)}</dd>
                </div>
                <div>
                  <dt>{estProlongation ? "Nouvelle fin" : "Fin"}</dt>
                  <dd>{formatDateHeure(debutPeriode + dureeMinutes * 60_000)}</dd>
                </div>
              </dl>
              <details className="pai-total-detail" open>
                <summary>
                  <span>Payez aujourd'hui</span>
                  <strong>{formatEuros(montant)}</strong>
                  <ChevronIcon />
                </summary>
                <div>
                  <span>
                    {estProlongation ? `Prolongation · ${formatAjout(dureeMinutes)}` : `Stationnement · ${formatDuree(dureeMinutes)}`} à{" "}
                    {formatEuros(place.tarifHoraire)} / h
                  </span>
                  <span>{formatEuros(montant)}</span>
                </div>
              </details>
            </div>

            {/* Fixée en bas de l'écran sur téléphone / tablette ; sous le total, dans le récapitulatif, sur ordinateur. */}
            <BarreAction>
              <div className="pai-total">
                <span>Total à payer</span>
                <strong>{formatEuros(montant)}</strong>
              </div>
              <button type="submit" disabled={envoi} className="sta-bouton">
                {envoi ? "Paiement en cours..." : "Confirmer le paiement"}
              </button>
            </BarreAction>

            <ul className="pai-garanties">
              <li>
                <ClocheIcon />
                Alerte {MINUTES_ALERTE} min avant la fin du stationnement
              </li>
              <li>
                <HorlogeIcon />
                Prolongation possible depuis l'application
              </li>
              <li>
                <CadenasIcon />
                Paiement simulé : aucun débit réel
              </li>
            </ul>
          </section>

          <div className="pai-etapes">
            {/* Durée */}
            <fieldset className="sta-carte pai-etape">
              <legend>{estProlongation ? "Durée à ajouter" : "Durée du stationnement"}</legend>
              <div className="pai-durees" style={{ gridTemplateColumns: `repeat(${durees.length}, minmax(0, 1fr))` }}>
                {durees.map((duree) => (
                  <label key={duree} className="pai-choix pai-choix--duree">
                    <input type="radio" name="duree" checked={duree === dureeMinutes} onChange={() => setDureeMinutes(duree)} />
                    <span>{estProlongation ? `+${formatAjout(duree)}` : formatDuree(duree)}</span>
                  </label>
                ))}
              </div>
            </fieldset>

            {/* Compte : facultatif. Connecté, le paiement est rattaché au compte ; sinon il se fait sans compte. */}
            {utilisateur ? (
              <EtapeRepliable titre="Compte" resume={`Connecté en tant que ${utilisateur.prenom}`}>
                <dl className="pai-infos">
                  <div>
                    <dt>Prénom</dt>
                    <dd>{utilisateur.prenom}</dd>
                  </div>
                  <div>
                    <dt>Nom</dt>
                    <dd>{utilisateur.nom}</dd>
                  </div>
                  <div>
                    <dt>E-mail</dt>
                    <dd>{utilisateur.email}</dd>
                  </div>
                </dl>
                <p style={{ marginTop: 14 }}>
                  Ce paiement et ce stationnement seront rattachés à votre compte : vous les retrouverez dans{" "}
                  <Link to="/mon-compte" className="pai-lien">
                    Mon compte
                  </Link>
                  .
                </p>
              </EtapeRepliable>
            ) : (
              <EtapeRepliable titre="Compte" resume="Paiement sans compte">
                <p>
                  Vous payez sans compte : ce paiement ne sera rattaché à aucun compte.{" "}
                  <Link to="/connexion" state={versConnexion} className="pai-lien">
                    Se connecter
                  </Link>{" "}
                  ou{" "}
                  <Link to="/inscription" state={versConnexion} className="pai-lien">
                    créer un compte
                  </Link>{" "}
                  pour le retrouver ensuite dans « Mon compte ».
                </p>
              </EtapeRepliable>
            )}

            <EtapeRepliable titre="Véhicule" resume={`${VEHICULE_TEST} · véhicule de test`}>
              <dl className="pai-infos">
                <div>
                  <dt>Immatriculation</dt>
                  <dd>{VEHICULE_TEST}</dd>
                </div>
                <div>
                  <dt>Type</dt>
                  <dd>Voiture</dd>
                </div>
              </dl>
            </EtapeRepliable>

            {/* Moyen de paiement */}
            <fieldset className="sta-carte pai-etape">
              <legend>
                Moyen de paiement <CadenasIcon />
              </legend>

              {erreur && (
                <div ref={erreurRef} role="alert" className="pai-alerte">
                  <strong>{erreur.titre}</strong>
                  <span>
                    {erreur.texte} {erreur.suite}
                  </span>
                  {erreur.type === "PLACE_PRISE" && <Link to={plan}>Retour au plan du parking</Link>}
                  {erreur.type === "SESSION_EXPIREE" && (
                    <Link to="/connexion" state={versConnexion}>
                      Se reconnecter
                    </Link>
                  )}
                  {erreur.type === "STATIONNEMENT_TERMINE" && <Link to={plan}>Choisir une nouvelle place</Link>}
                </div>
              )}

              <div className="pai-moyens">
                {MOYENS.map((option) => (
                  <label key={option.cle} className="pai-choix pai-choix--moyen">
                    <input type="radio" name="moyen" checked={option.cle === moyenCle} onChange={() => choisirMoyen(option.cle)} />
                    <span>
                      <CarteIcon />
                      {option.libelle}
                    </span>
                  </label>
                ))}
              </div>

              {moyenCle === "autre-carte" && (
                <div className="pai-saisie">
                  <label htmlFor="numero-carte">Numéro de carte</label>
                  <input
                    id="numero-carte"
                    type="text"
                    inputMode="numeric"
                    autoComplete="off"
                    placeholder="Carte de test, ex. 4242 4242 4242 4242"
                    value={autreCarte}
                    onChange={(e) => {
                      setAutreCarte(e.target.value);
                      setErreur(null);
                    }}
                  />
                </div>
              )}

              {/* Cartes de test du paiement simulé, repliées par défaut */}
              <details className="pai-demo">
                <summary>
                  Mode démonstration
                  <ChevronIcon />
                </summary>
                <p>Cartes de test, à utiliser avec « Autre carte » :</p>
                <ul>
                  {CARTES_DE_TEST.map((carte) => (
                    <li key={carte.numero}>
                      <code>{carte.numero}</code>
                      <span>{carte.effet}</span>
                      <button type="button" onClick={() => utiliserCarteDeTest(carte.numero)}>
                        Utiliser
                      </button>
                    </li>
                  ))}
                </ul>
              </details>
            </fieldset>
          </div>
        </form>
      )}
    </EcranStationnement>
  );
}

/** Étape en lecture seule, repliée par défaut : son titre, un résumé, et le détail quand on l'ouvre. */
function EtapeRepliable({ titre, resume, children }) {
  return (
    <details className="sta-carte pai-etape pai-etape--repliable">
      <summary>
        <span className="pai-etape-titre">{titre}</span>
        <span className="pai-etape-resume">
          <CocheIcon />
          {resume}
        </span>
        <ChevronIcon />
      </summary>
      <div className="pai-etape-contenu">{children}</div>
    </details>
  );
}

const ICONE = { width: 22, height: 22, viewBox: "0 0 24 24", fill: "none", stroke: "currentColor", strokeWidth: 1.6, strokeLinecap: "round", strokeLinejoin: "round", "aria-hidden": true };

function VoitureIcon() {
  return (
    <svg {...ICONE}>
      <path d="M3 15.5v-2.2a2 2 0 0 1 1.3-1.9l1.2-.4 1.6-3.3A2 2 0 0 1 8.9 6.5h6.2a2 2 0 0 1 1.8 1.2l1.6 3.3 1.2.4a2 2 0 0 1 1.3 1.9v2.2a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1Z" />
      <circle cx="7.5" cy="14" r="1" />
      <circle cx="16.5" cy="14" r="1" />
      <path d="M6 11h12" />
    </svg>
  );
}

function RepereIcon() {
  return (
    <svg {...ICONE}>
      <path d="M12 21s7-6.2 7-11.5A7 7 0 0 0 5 9.5C5 14.8 12 21 12 21Z" />
      <path d="M10.3 12.5V7h2.2a1.8 1.8 0 0 1 0 3.6h-2.2" />
    </svg>
  );
}

function ClocheIcon() {
  return (
    <svg {...ICONE}>
      <path d="M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15L6 16Z" />
      <path d="M10 20.5a2 2 0 0 0 4 0" />
    </svg>
  );
}

function HorlogeIcon() {
  return (
    <svg {...ICONE}>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M12 7.5V12l3 2" />
    </svg>
  );
}

function CocheIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <polyline points="5 12.5 10 17.5 19 7" />
    </svg>
  );
}

function ChevronIcon() {
  return (
    <svg className="pai-chevron" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <polyline points="6 9 12 15 18 9" />
    </svg>
  );
}

function CadenasIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <rect x="5" y="11" width="14" height="9" rx="2" />
      <path d="M8 11V8a4 4 0 0 1 8 0v3" />
    </svg>
  );
}

function CarteIcon() {
  return (
    <svg className="pai-icone" width="34" height="24" viewBox="0 0 34 24" aria-hidden="true">
      <rect width="34" height="24" rx="5" fill="currentColor" />
      <rect x="8" y="6.5" width="18" height="11" rx="2" fill="none" stroke="#FFFFFF" strokeWidth="1.6" />
      <line x1="8" y1="10.5" x2="26" y2="10.5" stroke="#FFFFFF" strokeWidth="1.6" />
    </svg>
  );
}

/** "30 min", "1 h", "1 h 30" */
export function formatDuree(minutes) {
  if (minutes < 60) return `${minutes} min`;
  const reste = minutes % 60;
  return reste === 0 ? `${minutes / 60} h` : `${Math.floor(minutes / 60)} h ${String(reste).padStart(2, "0")}`;
}

/** Durée ajoutée par une prolongation, toujours en minutes comme sur l'écran de prolongation : "60 min". */
export function formatAjout(minutes) {
  return `${minutes} min`;
}

/** Les boutons radio, le survol et le focus clavier ne s'écrivent pas en styles en ligne. */
const STYLES_PAIEMENT = `
  /* Téléphone / tablette : récapitulatif, puis les étapes, puis la barre d'action fixée en bas. */
  .pai-formulaire { display: flex; flex-direction: column; gap: 16px; padding-bottom: 28px; }
  .pai-etapes { display: flex; flex-direction: column; gap: 16px; }

  /* Récapitulatif */
  .pai-recap { gap: 22px; padding: 22px; }
  .pai-parking { display: flex; align-items: center; gap: 16px; }
  .pai-pastille {
    width: 72px; height: 72px; border-radius: 14px; flex-shrink: 0;
    display: flex; align-items: center; justify-content: center;
    background: ${theme.accent}; color: #FFFFFF; font-size: 32px; font-weight: 800;
  }
  .pai-parking-nom { font-size: 18px; font-weight: 700; line-height: 1.3; }
  .pai-parking-adresse { margin-top: 4px; font-size: 14px; color: ${theme.muted}; }
  .pai-atouts, .pai-garanties { margin: 0; padding: 0; list-style: none; display: flex; flex-direction: column; gap: 14px; }
  .pai-atouts li { display: flex; align-items: center; gap: 12px; font-size: 14.5px; font-weight: 600; }
  .pai-atouts svg, .pai-garanties svg { flex-shrink: 0; color: ${theme.accent}; }
  .pai-garanties { padding-top: 22px; border-top: 1px solid ${theme.border}; }
  .pai-garanties li { display: flex; align-items: center; gap: 12px; font-size: 14.5px; color: ${theme.ink}; }
  .pai-garanties svg { width: 22px; height: 22px; }
  /* Version sobre : pas d'icône décorative devant les lignes, des listes simples et plus discrètes. */
  .pai-atouts svg, .pai-garanties svg { display: none; }
  .pai-atouts { gap: 4px; }
  .pai-atouts li { font-weight: 500; color: ${theme.muted}; }
  .pai-atouts li:first-child { font-weight: 600; color: ${theme.ink}; }
  .pai-garanties { gap: 6px; }
  .pai-garanties li { font-size: 13px; color: ${theme.muted}; }
  .pai-titre { margin: 0 0 14px; font-size: 18px; font-weight: 700; color: ${theme.ink}; }

  .pai-prix { margin: 0; display: flex; flex-direction: column; gap: 14px; padding-bottom: 18px; border-bottom: 1px solid ${theme.borderStrong}; }
  .pai-prix div, .pai-total-detail summary, .pai-total-detail > div { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; }
  .pai-prix dt { font-size: 14.5px; color: ${theme.muted}; }
  .pai-prix dd { margin: 0; font-size: 14.5px; color: ${theme.muted}; text-align: right; }
  .pai-total-detail { padding-top: 18px; }
  .pai-total-detail summary { cursor: pointer; list-style: none; align-items: center; font-size: 15.5px; font-weight: 700; color: ${theme.ink}; }
  .pai-total-detail summary::-webkit-details-marker { display: none; }
  .pai-total-detail summary span { flex: 1; }
  .pai-total-detail summary strong { font-weight: 700; }
  .pai-total-detail > div { margin-top: 14px; font-size: 14.5px; color: ${theme.ink}; }
  .pai-total-detail > div span:last-child { white-space: nowrap; }
  .pai-chevron { flex-shrink: 0; color: ${theme.muted}; transition: transform 0.2s ease; }
  details[open] > summary .pai-chevron { transform: rotate(180deg); }
  .pai-total-detail summary:focus-visible, .pai-etape--repliable summary:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 4px; border-radius: 6px; }

  /* Étapes : une carte par étape, avec son titre. */
  .pai-etape { margin: 0; min-width: 0; gap: 16px; padding: 22px; }
  .pai-etape legend, .pai-etape-titre { font-size: 18px; font-weight: 700; color: ${theme.ink}; }
  .pai-etape legend { float: left; width: 100%; padding: 0; margin: 0; display: flex; align-items: center; gap: 10px; }
  .pai-etape legend svg { width: 18px; height: 18px; color: ${theme.accent}; }
  .pai-etape--repliable { gap: 0; }
  .pai-etape--repliable summary { cursor: pointer; list-style: none; display: flex; align-items: center; flex-wrap: wrap; gap: 6px 14px; }
  .pai-etape--repliable summary::-webkit-details-marker { display: none; }
  .pai-etape-titre { flex: 1; min-width: 140px; }
  .pai-etape-resume { display: flex; align-items: center; gap: 6px; min-width: 0; font-size: 13.5px; color: ${theme.muted}; overflow-wrap: anywhere; }
  .pai-etape-resume svg { flex-shrink: 0; color: ${theme.success}; }
  .pai-etape-contenu { margin-top: 16px; padding-top: 16px; border-top: 1px solid ${theme.border}; font-size: 14px; color: ${theme.muted}; line-height: 1.5; }
  .pai-etape-contenu p { margin: 0; }
  .pai-lien { color: ${theme.accent}; font-weight: 700; text-decoration: none; }
  .pai-lien:hover { text-decoration: underline; }
  .pai-lien:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; border-radius: 4px; }
  .pai-infos { margin: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 14px; }
  .pai-infos dt { font-size: 12.5px; color: ${theme.muted}; }
  .pai-infos dd { margin: 2px 0 0; font-size: 15px; font-weight: 600; color: ${theme.ink}; overflow-wrap: anywhere; }

  /* Choix en boutons radio : la case native est masquée, c'est l'encadré qui montre l'état. */
  .pai-choix { position: relative; cursor: pointer; }
  .pai-choix input { position: absolute; opacity: 0; width: 0; height: 0; }
  .pai-choix > span {
    display: flex; align-items: center; box-sizing: border-box;
    background: ${theme.surface}; border: 1px solid ${theme.borderStrong}; border-radius: 12px;
    font-size: 14px; font-weight: 700; color: ${theme.ink};
    transition: background 0.15s ease, border-color 0.15s ease, color 0.15s ease, box-shadow 0.15s ease;
  }
  .pai-choix input:focus-visible + span { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  @media (hover: hover) {
    .pai-choix:hover > span { border-color: ${theme.accent}; }
  }

  .pai-durees { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px; }
  .pai-choix--duree > span { justify-content: center; min-height: 48px; }
  .pai-choix--duree input:checked + span { background: ${theme.accent}; border-color: ${theme.accent}; color: #FFFFFF; }

  .pai-moyens { display: flex; flex-direction: column; gap: 8px; }
  .pai-choix--moyen > span { gap: 12px; min-height: 56px; padding: 0 48px 0 14px; }
  /* Pastille ronde à droite : vide, puis pleine quand le moyen est choisi. */
  .pai-choix--moyen > span::after {
    content: ""; position: absolute; right: 16px; top: 50%; width: 20px; height: 20px; margin-top: -10px;
    box-sizing: border-box; border-radius: 50%; border: 2px solid ${theme.borderStrong}; background: ${theme.surface};
  }
  .pai-choix--moyen input:checked + span { border-color: ${theme.accent}; box-shadow: 0 0 0 1px ${theme.accent}; }
  .pai-choix--moyen input:checked + span::after { border: 6px solid ${theme.accent}; }
  .pai-icone { flex-shrink: 0; color: ${theme.accent}; }

  .pai-saisie { display: flex; flex-direction: column; gap: 6px; }
  .pai-saisie label { font-size: 12.5px; font-weight: 700; color: ${theme.muted}; }
  .pai-saisie input {
    min-height: 48px; padding: 0 14px; box-sizing: border-box; border-radius: 12px;
    border: 1px solid ${theme.borderStrong}; background: ${theme.surface}; color: ${theme.ink};
    font: 600 15px inherit; font-family: inherit; letter-spacing: 0.04em;
  }
  .pai-saisie input:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }

  .pai-alerte {
    display: flex; flex-direction: column; gap: 4px; padding: 14px 16px; border-radius: 12px;
    background: #FEF2F2; border: 1px solid #FECACA; color: #991B1B; font-size: 13.5px; line-height: 1.45;
  }
  .pai-alerte strong { font-size: 15px; }
  .pai-alerte a { color: #991B1B; font-weight: 700; }

  .pai-demo { border-radius: 12px; border: 1px dashed ${theme.borderStrong}; color: ${theme.muted}; font-size: 12.5px; line-height: 1.4; }
  .pai-demo summary {
    cursor: pointer; list-style: none; display: flex; align-items: center; justify-content: space-between; gap: 10px;
    padding: 12px 14px; font-size: 13px; font-weight: 700; color: ${theme.ink}; border-radius: 12px;
  }
  .pai-demo summary::-webkit-details-marker { display: none; }
  .pai-demo summary:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }
  .pai-demo p { margin: 0; padding: 0 14px; }
  .pai-demo ul { margin: 8px 0 0; padding: 0 14px 14px; list-style: none; display: flex; flex-direction: column; gap: 6px; }
  .pai-demo li { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 10px; }
  .pai-demo code { font: 600 12.5px ui-monospace, SFMono-Regular, Menlo, monospace; color: ${theme.ink}; }
  .pai-demo li span { flex: 1; min-width: 120px; }
  .pai-demo button {
    cursor: pointer; padding: 6px 12px; border-radius: 8px; border: 1px solid ${theme.borderStrong};
    background: ${theme.surface}; color: ${theme.ink}; font: 700 12.5px inherit; font-family: inherit;
  }
  .pai-demo button:focus-visible { outline: 3px solid ${theme.ink}; outline-offset: 2px; }

  .pai-total { display: flex; align-items: baseline; justify-content: space-between; font-size: 13.5px; color: ${theme.muted}; }
  .pai-total strong { font-size: 22px; font-weight: 800; color: ${theme.ink}; }

  /* Ordinateur : le récapitulatif à gauche, les étapes à droite. */
  @media (min-width: 900px) {
    .pai-formulaire { display: grid; grid-template-columns: minmax(320px, 416px) minmax(0, 1fr); gap: 24px; padding-bottom: 0; align-items: start; }
    .pai-recap { position: sticky; top: 24px; padding: 24px; }
    .pai-etape { padding: 24px; }
    /* Le total est déjà affiché juste au-dessus du bouton. */
    .pai-recap .pai-total { display: none; }
  }
`;
