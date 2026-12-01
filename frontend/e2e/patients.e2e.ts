import { Page, expect, test } from '@playwright/test';
import { motDePasseDemo, seConnecter, seDeconnecter, suffixe } from './outils';

/** Attend l'accueil, pour que la redirection d'après connexion ne remplace pas la page ouverte. */
async function ouvrirPatients(page: Page) {
  await expect(page.getByRole('heading', { name: /^Bonjour/ })).toBeVisible();
  await page.getByRole('link', { name: 'Patients', exact: true }).click();
  await expect(page.locator('tbody tr').first()).toBeVisible();
}

async function ouvrirDossier(page: Page, nom: string) {
  await ouvrirPatients(page);
  // La recherche part pendant la frappe, sans bouton à cliquer.
  await page.getByLabel('Nom ou prénom').fill(nom);
  await page.getByRole('link', { name: nom }).click();
  await expect(page.getByRole('heading', { name: `Inès ${nom}` })).toBeVisible();
}

test.describe('Dossier patient', () => {
  test('la secrétaire crée un dossier, le dentiste ajoute une allergie, l’assistant la consulte', async ({
    page,
  }) => {
    const nom = `Parcours${suffixe()}`;

    // Secrétariat : identité seulement, aucun bloc médical.
    await seConnecter(page, 'secretaire.demo', motDePasseDemo());
    await ouvrirPatients(page);
    await page.getByRole('button', { name: 'Nouveau dossier' }).click();
    await page.getByLabel('Nom', { exact: true }).fill(nom);
    await page.getByLabel('Prénom', { exact: true }).fill('Inès');
    await page.getByLabel('Date de naissance').fill('2001-04-09');
    await page.getByRole('button', { name: 'Créer le dossier' }).click();
    await expect(page.getByRole('heading', { name: `Inès ${nom}` })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Allergies' })).toHaveCount(0);
    const id = page.url().split('/').pop()!;
    expect((await page.request.get(`/api/v1/patients/${id}/dossier-medical`)).status()).toBe(403);
    await seDeconnecter(page);

    // Dentiste : écrit le dossier médical.
    await seConnecter(page, 'dentiste.demo', motDePasseDemo());
    await ouvrirDossier(page, nom);
    await page.getByRole('button', { name: 'Nouvelle allergie' }).click();
    await page.getByLabel('Substance').fill('Latex');
    await page.getByLabel('Sévère', { exact: true }).check();
    await page.getByRole('button', { name: 'Ajouter l’allergie' }).click();
    await expect(page.getByRole('status')).toContainText('Allergie ajoutée.');
    await expect(page.locator('.liste-dossier li').filter({ hasText: 'Latex' })).toContainText(
      'Sévère',
    );
    await seDeconnecter(page);

    // Assistant : lit le dossier médical, sans action d'écriture.
    await seConnecter(page, 'assistant.demo', motDePasseDemo());
    await ouvrirDossier(page, nom);
    await expect(page.locator('.liste-dossier li').filter({ hasText: 'Latex' })).toBeVisible();
    await expect(page.getByRole('button', { name: /Retirer/ })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Nouvelle allergie' })).toHaveCount(0);
    await expect(page.locator('.bandeau-allergies')).toContainText('Latex (sévère)');
    await expect(page.getByRole('button', { name: 'Archiver le dossier' })).toHaveCount(0);
  });

  test('l’administrateur n’a accès à aucun dossier patient', async ({ page }) => {
    await seConnecter(page, 'admin.demo', motDePasseDemo());

    await expect(page.getByRole('link', { name: 'Patients', exact: true })).toHaveCount(0);
    expect((await page.request.get('/api/v1/patients')).status()).toBe(403);
  });
});
