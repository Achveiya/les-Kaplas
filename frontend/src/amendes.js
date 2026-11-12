// Amendes du conducteur (GET /api/amendes) et leur paiement en ligne (POST /api/amendes/{id}/paiement).
import { jetonSession } from "./session";

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "";

async function appeler(chemin, corps) {
  const reponse = await fetch(`${API_BASE_URL}${chemin}`, {
    method: corps ? "POST" : "GET",
    headers: { Authorization: `Bearer ${jetonSession()}`, ...(corps ? { "Content-Type": "application/json" } : {}) },
    body: corps ? JSON.stringify(corps) : undefined,
  }).catch(() => null);
  const contenu = await reponse?.json().catch(() => null);
  if (reponse?.ok) return contenu;
  throw new Error(contenu?.message ?? "Le serveur ne répond pas. Réessayez dans un instant.");
}

export const fetchMesAmendes = () => appeler("/api/amendes");
export const payerAmende = (id, moyen, numeroCarte) => appeler(`/api/amendes/${id}/paiement`, { moyen, numeroCarte });
export const aPayer = (amendes) => (amendes ?? []).filter((a) => a.statut === "EMISE");
