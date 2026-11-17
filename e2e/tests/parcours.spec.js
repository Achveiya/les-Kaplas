import { expect, test } from "@playwright/test";
import { COMPTES, MOT_DE_PASSE, connecter } from "./outils.js";

test("un invité continue sans compte et arrive sur la carte", async ({ page }) => {
  await page.goto("/connexion");
  await page.getByRole("button", { name: "Continuer sans compte" }).click();
  await expect(page).toHaveURL("/");
  await expect(page.getByText("Trouver une place")).toBeVisible();
  await expect(page.locator(".gab-puce")).toContainText("Votre véhicule");
});

test("connexion par le formulaire, puis redirection selon le rôle", async ({ page }) => {
  await page.goto("/connexion");
  await page.locator('input[type="email"]').fill(COMPTES.gestionnaire);
  await page.locator('input[type="password"]').fill(MOT_DE_PASSE);
  await page.getByRole("button", { name: "Se connecter" }).click();
  await expect(page).toHaveURL(/\/gestionnaire\/occupation/);
  await expect(page.getByRole("heading", { name: "Suivi de l'occupation" })).toBeVisible();
});

test("le conducteur réserve en payant d'avance, puis annule et est remboursé", async ({ page, request }) => {
  await connecter(page, request, COMPTES.conductrice);
  await page.goto("/choisir-place?parkingId=1");
  await page.locator('button[aria-label^="Place A04,"]').click();
  const fiche = page.locator(".choix-fiche-action");
  await fiche.getByRole("radio", { name: "Plus tard" }).click();
  await fiche.getByRole("link", { name: "Réserver", exact: true }).click();

  await page.locator("label").filter({ hasText: "Dans 2 h" }).click();
  await page.getByRole("button", { name: /^Continuer/ }).click();
  await expect(page.getByText(/Annulation gratuite jusqu'à/)).toBeVisible();
  await page.getByRole("button", { name: /^Payer et réserver/ }).click();

  await expect(page.getByRole("heading", { name: "Réservation confirmée" })).toBeVisible();
  await expect(page.locator(".res-statut").first()).toHaveText("À venir");

  await page.getByRole("button", { name: "Annuler ma réservation" }).click();
  await expect(page.getByText(/Vous serez remboursé de/)).toBeVisible();
  await page.getByRole("button", { name: "Oui, annuler" }).click();
  await expect(page.getByText("Remboursé")).toBeVisible();
});

test("le conducteur voit son amende et la paie en ligne", async ({ page, request }) => {
  await connecter(page, request, COMPTES.conductrice);
  await page.goto("/mon-compte");
  await page.getByText(/amende.* à payer/).click();
  await page.getByRole("button", { name: /^Payer 35,00/ }).first().click();
  await expect(page.getByText(/Payée le/).first()).toBeVisible();
});

test("l'agent contrôle un véhicule en règle et un véhicule en infraction", async ({ page, request }) => {
  await connecter(page, request, COMPTES.agent);
  await page.goto("/agent");
  for (const [plaque, statut] of [["GH-789-JK", "En règle"], ["EF-456-GH", "En infraction"]]) {
    await page.getByLabel("Plaque d'immatriculation").fill(plaque);
    await page.getByRole("button", { name: "Contrôler" }).first().click();
    await expect(page.locator(".ag-etiquette")).toHaveText(statut);
    await page.getByRole("link", { name: "← Retour" }).click();
  }
});

test("le serveur refuse une route du gestionnaire à un conducteur", async ({ request }) => {
  const connexion = await request.post("/api/auth/connexion", { data: { email: COMPTES.conductrice, motDePasse: MOT_DE_PASSE } });
  const { jeton } = await connexion.json();
  const reponse = await request.get("/api/gestionnaire/occupation", { headers: { Authorization: `Bearer ${jeton}` } });
  expect(reponse.status()).toBe(403);
  expect((await request.get("/api/gestionnaire/occupation")).status()).toBe(401);
});
