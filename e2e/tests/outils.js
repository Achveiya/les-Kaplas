export const MOT_DE_PASSE = "demo-kaplas"; // comptes fictifs du jeu de données de démo
export const COMPTES = {
  conductrice: "camille.martin@example.com",
  agent: "sami.durand@example.com",
  gestionnaire: "nathalie.roux@example.com",
};

/** Ouvre une session sans passer par le formulaire (déjà testé à part). */
export async function connecter(page, request, email) {
  const reponse = await request.post("/api/auth/connexion", { data: { email, motDePasse: MOT_DE_PASSE } });
  const session = await reponse.json();
  await page.goto("/api/gabarits");
  await page.evaluate((s) => localStorage.setItem("parkandsee.session", JSON.stringify({ jeton: s.jeton, utilisateur: s.utilisateur })), session);
  return session.jeton;
}
