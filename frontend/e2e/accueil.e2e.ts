import { expect, test } from '@playwright/test';

test.describe("Page d'accueil", () => {
  test('envoie un visiteur anonyme vers la connexion, avec le bandeau et la version de l API', async ({
    page,
  }) => {
    await page.goto('/');

    await expect(page).toHaveURL('/connexion?retour=%2F');
    await expect(page).toHaveTitle('Connexion | DentaFlow');
    await expect(page.getByRole('heading', { level: 1, name: 'DentaFlow' })).toBeVisible();
    await expect(page.getByRole('note')).toContainText(
      'toutes les données de cette application sont fictives',
    );
    await expect(page.getByText(/API disponible, version \S+/)).toBeVisible();
  });

  test('ramène une route inconnue vers la connexion sans erreur ni violation de CSP', async ({
    page,
  }) => {
    const erreurs: string[] = [];
    page.on('console', (message) => {
      if (message.type() === 'error') {
        erreurs.push(message.text());
      }
    });

    await page.goto('/agenda/semaine');

    await expect(page).toHaveURL(/\/connexion/);
    await expect(page.getByRole('heading', { name: 'Connexion' })).toBeVisible();
    expect(erreurs).toEqual([]);
  });
});
