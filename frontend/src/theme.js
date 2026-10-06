// Tokens de couleur partagés, repris de la maquette validée au Daily.
export const theme = {
  accent: "#1D6FE0",
  ink: "#12151C",
  muted: "#667085",
  mutedLight: "#94A0AD",
  border: "#EBEEF2",
  borderStrong: "#D9DEE5",
  bg: "#F5F7FA",
  surface: "#FFFFFF",
  success: "#16A34A",
  successBg: "#E5F5E9",
  warning: "#D97706",
  danger: "#DC2626",
  disabled: "#94A3B8",
  // Fond de carte / plan, cases de places et favoris (maquette écrans 3 et 4)
  map: "#E7EDF2",
  road: "#FFFFFF",
  roadSmall: "#F4F7FA",
  park: "#D5E9D8",
  placeLibreBorder: "#AFC8EE",
  placeOccupee: "#D0D6DD",
  placeOccupeeBorder: "#C7CDD5",
  placeOccupeeText: "#8B95A1",
  chip: "#F3F5F8",
  stat: "#F7F9FA",
  successText: "#16803D",
  star: "#F5B301",
  // Plan des places : le code du prototype d'Achveiya (vert = libre, rouge = occupée), en teintes claires.
  // Les textes sont assez foncés pour rester lisibles sur leur fond (contraste AA).
  planLibreFond: "#E5F5E9",
  planLibreBord: "#8FD3A6",
  planLibreTexte: "#14532D",
  planOccupeeFond: "#FDECEC",
  planOccupeeBord: "#F5B5B5",
  planOccupeeTexte: "#991B1B",
  // Bandeau d'avertissement (même orange que l'alerte d'expiration de la maquette US4)
  warningBg: "#FEF3E2",
  warningBorder: "#F8D9A8",
  warningText: "#9A4B05",
};

export function disponibiliteColor(nbLibres, nbTotal) {
  if (!nbTotal || nbLibres === 0) return theme.disabled;
  const ratio = nbLibres / nbTotal;
  if (ratio < 0.25) return theme.warning;
  return theme.success;
}
