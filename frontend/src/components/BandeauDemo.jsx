import React, { useSyncExternalStore } from "react";
import { abonnerModeDemo, estEnModeDemo } from "../api";
import { theme } from "../theme";

/**
 * Bandeau affiché quand le backend est injoignable et que l'écran montre les données de
 * démonstration de src/api.js. N'affiche rien quand les données viennent du vrai backend.
 * Réutilisable dans n'importe quel écran : <BandeauDemo />.
 */
export default function BandeauDemo({ style }) {
  const actif = useSyncExternalStore(abonnerModeDemo, estEnModeDemo);
  if (!actif) return null;

  return (
    <div
      role="status"
      style={{
        display: "flex",
        alignItems: "center",
        gap: 8,
        padding: "8px 12px",
        borderRadius: 10,
        background: theme.warningBg,
        border: `1px solid ${theme.warningBorder}`,
        color: theme.warningText,
        fontSize: 12.5,
        fontWeight: 600,
        ...style,
      }}
    >
      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" style={{ flexShrink: 0 }}>
        <path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h16.9a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z" />
        <line x1="12" y1="9" x2="12" y2="13" />
        <line x1="12" y1="17" x2="12.01" y2="17" />
      </svg>
      Données de démonstration : le serveur est injoignable.
    </div>
  );
}
