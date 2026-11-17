/**
 * Modal : Gestion des règles d'accès par zone
 * User Story : US14 – Règles de contrôle d'accès par zone (SCRUM-72)
 * 
 * Ce composant permet à un gestionnaire d'afficher, créer et supprimer les règles
 * de restriction appliquées à une zone spécifique (ex: réservation réservée aux MOTO,
 * plages horaires d'accès restreint, liste blanche d'emails ou de plaques).
 */

import React, { useState, useEffect } from 'react';

export default function GestionReglesModal({ zoneId, zoneCode, onClose, jetonAuth }) {
  const [regles, setRegles] = useState([]);
  const [typeVehicule, setTypeVehicule] = useState('');
  const [heureDebut, setHeureDebut] = useState('');
  const [heureFin, setHeureFin] = useState('');
  const [listeBlancheText, setListeBlancheText] = useState('');
  const [erreur, setErreur] = useState(null);
  // SCRUM-73 : historique des modifications, enregistré et daté par le serveur (partagé entre gestionnaires).
  const [historique, setHistorique] = useState([]);

  const chargerHistorique = async () => {
    try {
      const res = await fetch(`/api/zones/${zoneId}/regles/historique`, {
        headers: { Authorization: `Bearer ${jetonAuth}` }
      });
      if (res.ok) setHistorique(await res.json());
    } catch (err) {
      console.error("Erreur lors du chargement de l'historique", err);
    }
  };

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
        chargerHistorique();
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
        chargerHistorique();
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
                  {r.typeVehiculeAutorise && <div> Réservé : <strong>{r.typeVehiculeAutorise}</strong></div>}
                  {r.heureDebut && <div> Horaires : {r.heureDebut} - {r.heureFin}</div>}
                  {r.listeBlanche?.length > 0 && <div> Liste blanche : {r.listeBlanche.join(', ')}</div>}
                </div>
                <button onClick={() => handleSupprimer(r.id)} style={styles.btnDanger}>
                  Supprimer
                </button>
              </li>
            ))}
          </ul>
        )}

        {/* SCRUM-73 : historique des modifications (Achveiya : interface ; données enregistrées par le serveur) */}
        <h3 style={{ margin: '20px 0 10px 0', fontSize: '16px' }}>Historique des modifications</h3>
        {historique.length === 0 ? (
          <p style={{ color: '#666', fontSize: '14px' }}>Aucune modification enregistrée pour cette zone.</p>
        ) : (
          <ul style={{ listStyle: 'none', padding: 0, margin: 0, fontSize: '13px' }}>
            {historique.map((h) => (
              <li key={h.id} style={{ padding: '6px 0', borderBottom: '1px solid #f1f5f9' }}>
                <strong>{new Date(h.faitLe).toLocaleString('fr-FR', { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' })}</strong>{' '}
                · {h.auteur} · {h.description}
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