// Tokens de couleur partagés, repris de la maquette validée au Daily
// (https://claude.ai/artifact/76ytNsFN25DRFjdG7V1QuT).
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
};

export function disponibiliteColor(nbLibres, nbTotal) {
  if (!nbTotal || nbLibres === 0) return theme.disabled;
  const ratio = nbLibres / nbTotal;
  if (ratio < 0.25) return theme.warning;
  return theme.success;
}
