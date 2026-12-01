import { expect, test } from '@playwright/test';
import { motDePasseDemo, seConnecter } from './outils';

test.describe('Journal d’audit', () => {
  test('l’administrateur voit sa connexion dans le journal et vérifie son intégrité', async ({
    page,
  }) => {
    await seConnecter(page, 'admin.demo', motDePasseDemo());
    await page.getByRole('link', { name: 'Journal d’audit' }).first().click();

    await expect(page.getByRole('heading', { name: 'Journal d’audit' })).toBeVisible();
    // D'autres tests écrivent dans le journal en parallèle : on cherche la ligne, pas sa position.
    await expect(
      page
        .locator('tbody tr')
        .filter({ hasText: 'Admin Fictif' })
        // Sensible à la casse : exclut « Déconnexion » et « Échec de connexion ».
        .filter({ hasText: /Connexion/ })
        .first(),
    ).toContainText('Administrateur');

    await page.getByRole('button', { name: 'Vérifier l’intégrité' }).click();
    await expect(page.getByRole('status')).toContainText('Journal intègre');
  });

  test('un compte sans rôle administrateur ne voit pas le journal', async ({ page, request }) => {
    await seConnecter(page, 'dentiste.demo', motDePasseDemo());

    await expect(page.getByRole('link', { name: 'Journal d’audit' })).toHaveCount(0);
    const reponse = await page.request.get('/api/v1/audit/entrees');
    expect(reponse.status()).toBe(403);
    expect((await request.get('/api/v1/audit/entrees')).status()).toBe(401);
  });
});
