import React from "react";
import { theme } from "../theme";

/**
 * Marque de l'application : le nom de l'équipe, Kaplas, et celui du produit, Park & See.
 * `compacte` : version en pastille, posée par-dessus la carte sur téléphone.
 */
export default function Marque({ compacte, style }) {
  return (
    <div
      style={{
        display: "inline-flex",
        alignItems: "center",
        gap: compacte ? 8 : 12,
        ...(compacte && {
          padding: "5px 12px 5px 5px",
          borderRadius: 999,
          background: theme.surface,
          boxShadow: "0 2px 8px rgba(18,21,28,0.10)",
        }),
        ...style,
      }}
    >
      <span
        aria-hidden="true"
        style={{
          width: compacte ? 26 : 40,
          height: compacte ? 26 : 40,
          borderRadius: compacte ? "50%" : 11,
          flexShrink: 0,
          display: "flex",
          alignItems: "center",
          justifyContent: "center",
          background: theme.accent,
          color: "#FFFFFF",
          fontSize: compacte ? 14 : 21,
          fontWeight: 800,
        }}
      >
        K
      </span>
      <span style={{ display: "flex", flexDirection: compacte ? "row" : "column", alignItems: compacte ? "baseline" : "flex-start", gap: compacte ? 6 : 0 }}>
        <span style={{ fontSize: compacte ? 15 : 22, fontWeight: 800, letterSpacing: "-0.01em", lineHeight: 1.15, color: theme.ink }}>
          Kaplas
        </span>
        <span style={{ fontSize: compacte ? 12 : 12.5, fontWeight: 600, color: theme.muted }}>Park &amp; See</span>
      </span>
    </div>
  );
}
