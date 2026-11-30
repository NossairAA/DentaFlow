import { expect, test } from '@playwright/test';

test.describe("Page d'accueil", () => {
  test('affiche le bandeau des données fictives et la version de l API', async ({ page }) => {
    await page.goto('/');

    await expect(page).toHaveTitle('DentaFlow');
    await expect(page.getByRole('heading', { level: 1, name: 'DentaFlow' })).toBeVisible();
    await expect(page.getByRole('note')).toContainText(
      'toutes les données de cette application sont fictives',
    );
    await expect(page.getByText(/API disponible, version \S+/)).toBeVisible();
  });

  test("ramène une route inconnue du front vers l'accueil sans erreur", async ({ page }) => {
    const erreurs: string[] = [];
    page.on('console', (message) => {
      if (message.type() === 'error') {
        erreurs.push(message.text());
      }
    });

    await page.goto('/agenda/semaine');

    await expect(page).toHaveURL('/');
    await expect(page.getByText(/API disponible/)).toBeVisible();
    expect(erreurs).toEqual([]);
  });
});
