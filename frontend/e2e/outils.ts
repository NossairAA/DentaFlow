import { Page, expect, test } from '@playwright/test';

/**
 * Mot de passe des comptes de démonstration, lu dans DENTAFLOW_DEMO_MOT_DE_PASSE. Jamais écrit dans
 * le dépôt. Les tests qui en ont besoin sont ignorés s'il est absent.
 */
export function motDePasseDemo(): string {
  const motDePasse = process.env['DENTAFLOW_DEMO_MOT_DE_PASSE'] ?? '';
  test.skip(motDePasse === '', 'DENTAFLOW_DEMO_MOT_DE_PASSE absent');
  return motDePasse;
}

export async function seConnecter(page: Page, identifiant: string, motDePasse: string) {
  await page.goto('/connexion');
  await page.getByLabel('Identifiant').fill(identifiant);
  await page.getByLabel('Mot de passe').fill(motDePasse);
  const reponse = page.waitForResponse(
    (r) => r.url().endsWith('/api/v1/session') && r.request().method() === 'POST',
  );
  await page.getByRole('button', { name: 'Se connecter' }).click();
  await reponse;
}

export async function seDeconnecter(page: Page) {
  await page.getByRole('button', { name: 'Se déconnecter' }).click();
  await expect(page).toHaveURL('/connexion');
}

/** Suffixe aléatoire pour créer des comptes fictifs sans collision d'un test à l'autre. */
export function suffixe(): string {
  return Math.random().toString(36).slice(2, 10);
}
