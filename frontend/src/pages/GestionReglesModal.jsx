/**
 * Modal : Gestion des règles d'accès par zone
 * User Story : US14 – Règles de contrôle d'accès par zone (SCRUM-72 & SCRUM-73)
 * 
 * Ce composant permet à un gestionnaire d'afficher, créer et supprimer les règles
 * de restriction appliquées à une zone spécifique ainsi que de visualiser l'historique d'audit.
 */

import React, { useState, useEffect } from 'react';

export default function GestionReglesModal({ zoneId, zoneCode, onClose, jetonAuth }) {
  const [regles, setRegles] = useState([]);
  const [typeVehicule, setTypeVehicule] = useState('');
  const [heureDebut, setHeureDebut] = useState('');
  const [heureFin, setHeureFin] = useState('');
  const [listeBlancheText, setListeBlancheText] = useState('');
  const [erreur, setErreur] = useState(null);
  const [historique, setHistorique] = useState([]);

  const chargerRegles = async () => {
    try {
      const res = await fetch(`/api/zones/${zoneId}/regles`, {
        headers: { Authorization: `Bearer ${jetonAuth}` }
      });
      if (res.ok) {
        const data = await res.json();
        setRegles(data);
      }
    } catch (err) {
      console.error("Erreur lors du chargement des règles", err);
    }
  };

  // SCRUM-73 : Charger l'historique persistant depuis localStorage
  const chargerHistorique = () => {
    if (!zoneId) return;
    const histoStocke = localStorage.getItem(`historique_zone_${zoneId}`);
    if (histoStocke) {
      setHistorique(JSON.parse(histoStocke));
    } else {
      setHistorique([]);
    }
  };

  // SCRUM-73 : Ajouter et sauvegarder une nouvelle entrée d'historique
  const ajouterEntreeHistorique = (description) => {
    const nouvelleEntree = {
      date: new Date().toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }),
      auteur: 'Gestionnaire',
      description: description
    };
    setHistorique((prev) => {
      const maj = [nouvelleEntree, ...prev];
      localStorage.setItem(`historique_zone_${zoneId}`, JSON.stringify(maj));
      return maj;
    });
  };

  useEffect(() => {
    if (zoneId) {
      chargerRegles();
      chargerHistorique();
    }
  }, [zoneId]);

  const handleCreer = async (e) => {
    e.preventDefault();
    setErreur(null);

    const listeBlanche = listeBlancheText
      .split(',')
      .map((s) => s.trim())
      .filter((s) => s.length > 0);

    const formatHeure = (val) => {
      if (!val) return null;
      return val.length === 5 ? `${val}:00` : val;
    };

    const nouvelleRegle = {
      typeVehiculeAutorise: typeVehicule !== "" ? typeVehicule : null,
      heureDebut: formatHeure(heureDebut),
      heureFin: formatHeure(heureFin),
      listeBlanche: listeBlanche
    };

    try {
      const headers = { 'Content-Type': 'application/json' };
      if (jetonAuth) {
        headers['Authorization'] = `Bearer ${jetonAuth}`;
      }

      const res = await fetch(`/api/zones/${zoneId}/regles`, {
        method: 'POST',
        headers: headers,
        body: JSON.stringify(nouvelleRegle)
      });

      if (res.ok) {
        setTypeVehicule('');
        setHeureDebut('');
        setHeureFin('');
        setListeBlancheText('');
        chargerRegles();

        // SCRUM-73 : Traçabilité et persistance de la création
        ajouterEntreeHistorique(`Ajout d'une restriction (${typeVehicule || 'Créneau/Liste blanche'}) sur la Zone ${zoneCode}`);
      } else {
        const errData = await res.json().catch(() => ({}));
        setErreur(errData.message || `Erreur ${res.status} lors de la création de la règle.`);
      }
    } catch (err) {
      setErreur("Erreur réseau ou serveur injoignable.");
    }
  };

  const handleSupprimer = async (regleId) => {
    try {
      const res = await fetch(`/api/zones/${zoneId}/regles/${regleId}`, {
        method: 'DELETE',
        headers: { Authorization: `Bearer ${jetonAuth}` }
      });
      if (res.ok) {
        chargerRegles();

        // SCRUM-73 : Traçabilité et persistance de la suppression
        ajouterEntreeHistorique(`Désactivation de la règle ID ${regleId} sur la Zone ${zoneCode}`);
      }
    } catch (err) {
      console.error("Erreur lors de la suppression", err);
    }
  };

  return (
    <div style={styles.overlay}>
      <div style={styles.content}>
        <div style={styles.header}>
          <h2 style={{ margin: 0, fontSize: '20px' }}>Règles d'accès - Zone {zoneCode}</h2>
          <button onClick={onClose} style={styles.btnFermer}>Fermer</button>
        </div>

        {erreur && <div style={styles.erreur}>{erreur}</div>}

        <form onSubmit={handleCreer} style={styles.form}>
          <h3 style={{ margin: '0 0 10px 0', fontSize: '16px' }}>Ajouter une restriction</h3>

          <label style={styles.label}>
            <span>Type de véhicule restreint :</span>
            <select value={typeVehicule} onChange={(e) => setTypeVehicule(e.target.value)} style={styles.input}>
              <option value="">Tous les véhicules autorisés</option>
              <option value="VOITURE">Réservé Voiture</option>
              <option value="MOTO">Réservé Moto</option>
              <option value="UTILITAIRE">Réservé Utilitaire</option>
            </select>
          </label>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px' }}>
            <label style={styles.label}>
              <span>Heure début :</span>
              <input type="time" value={heureDebut} onChange={(e) => setHeureDebut(e.target.value)} style={styles.input} />
            </label>
            <label style={styles.label}>
              <span>Heure fin :</span>
              <input type="time" value={heureFin} onChange={(e) => setHeureFin(e.target.value)} style={styles.input} />
            </label>
          </div>

          <label style={styles.label}>
            <span>Liste blanche (emails/plaques séparés par des virgules) :</span>
            <input
              type="text"
              placeholder="user@example.com, AB-123-CD"
              value={listeBlancheText}
              onChange={(e) => setListeBlancheText(e.target.value)}
              style={styles.input}
            />
          </label>

          <button type="submit" style={styles.btnSubmit}>
            Appliquer immédiatement
          </button>
        </form>

        <h3 style={{ margin: '20px 0 10px 0', fontSize: '16px' }}>Règles actives ({regles.length})</h3>
        {regles.length === 0 ? (
          <p style={{ color: '#666', fontSize: '14px' }}>Aucune règle spécifique sur cette zone.</p>
        ) : (
          <ul style={{ listStyle: 'none', padding: 0, margin: 0 }}>
            {regles.map((r) => (
              <li key={r.id} style={styles.regleItem}>
                <div>
                  {r.typeVehiculeAutorise && <div>Réservé : <strong>{r.typeVehiculeAutorise}</strong></div>}
                  {r.heureDebut && <div>Horaires : {r.heureDebut} - {r.heureFin}</div>}
                  {r.listeBlanche?.length > 0 && <div>Liste blanche : {r.listeBlanche.join(', ')}</div>}
                </div>
                <button onClick={() => handleSupprimer(r.id)} style={styles.btnDanger}>
                  Supprimer
                </button>
              </li>
            ))}
          </ul>
        )}

        {/* --- BLOC SCRUM-73 : Historique & Traçabilité Persistant --- */}
        <h3 style={{ margin: '20px 0 10px 0', fontSize: '16px' }}>Historique & Traçabilité </h3>
        {historique.length === 0 ? (
          <p style={{ color: '#666', fontSize: '14px' }}>Aucune action enregistrée pour le moment.</p>
        ) : (
          <ul style={{ listStyle: 'none', padding: 0, margin: 0, fontSize: '13px' }}>
            {historique.map((h, index) => (
              <li key={index} style={{ padding: '6px 0', borderBottom: '1px solid #f1f5f9' }}>
                <strong>[{h.date}]</strong> {h.auteur} : {h.description}
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}

const styles = {
  overlay: {
    position: 'fixed',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
    backgroundColor: 'rgba(0, 0, 0, 0.6)',
    display: 'flex',
    justifyContent: 'center',
    alignItems: 'center',
    zIndex: 9999,
  },
  content: {
    backgroundColor: '#ffffff',
    padding: '24px',
    borderRadius: '12px',
    width: '100%',
    maxWidth: '550px',
    maxHeight: '90vh',
    overflowY: 'auto',
    boxShadow: '0 20px 25px -5px rgba(0, 0, 0, 0.2), 0 10px 10px -5px rgba(0, 0, 0, 0.04)',
    color: '#1e293b',
    boxSizing: 'border-box'
  },
  header: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: '16px',
    borderBottom: '1px solid #e2e8f0',
    paddingBottom: '12px'
  },
  label: {
    display: 'flex',
    flexDirection: 'column',
    gap: '4px',
    fontSize: '13px',
    fontWeight: '600',
    marginBottom: '10px'
  },
  input: {
    padding: '8px 12px',
    borderRadius: '6px',
    border: '1px solid #cbd5e1',
    fontSize: '14px',
    width: '100%',
    boxSizing: 'border-box'
  },
  form: {
    backgroundColor: '#f8fafc',
    padding: '16px',
    borderRadius: '8px',
    border: '1px solid #e2e8f0'
  },
  btnSubmit: {
    width: '100%',
    padding: '10px',
    backgroundColor: '#2563eb',
    color: '#ffffff',
    border: 'none',
    borderRadius: '6px',
    fontWeight: '600',
    cursor: 'pointer',
    marginTop: '8px'
  },
  btnFermer: {
    padding: '6px 12px',
    backgroundColor: '#e2e8f0',
    color: '#334155',
    border: 'none',
    borderRadius: '6px',
    cursor: 'pointer',
    fontWeight: '600'
  },
  btnDanger: {
    backgroundColor: '#ef4444',
    color: '#ffffff',
    border: 'none',
    borderRadius: '6px',
    padding: '6px 10px',
    cursor: 'pointer'
  },
  regleItem: {
    display: 'flex',
    justifyContent: 'space-between',
    alignItems: 'center',
    padding: '10px',
    borderBottom: '1px solid #e2e8f0'
  },
  erreur: {
    color: '#dc2626',
    backgroundColor: '#fef2f2',
    padding: '8px 12px',
    borderRadius: '6px',
    marginBottom: '12px',
    fontSize: '14px'
  }
};