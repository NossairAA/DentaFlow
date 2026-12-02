import AxeBuilder from '@axe-core/playwright';
import { Page, expect, test } from '@playwright/test';
import { motDePasseDemo, seConnecter } from './outils';

/** Audit automatique axe-core sur les critères WCAG 2.1 niveaux A et AA. */
async function auditer(page: Page) {
  const resultat = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  expect(resultat.violations).toEqual([]);
}

test.describe('Accessibilité', () => {
  test('la page de connexion ne présente aucune violation WCAG 2.1 AA détectable', async ({
    page,
  }) => {
    await page.goto('/connexion');
    await expect(page.getByText(/API disponible/)).toBeVisible();
    await seConnecter(page, 'inconnu.demo', 'Phrase de passe fictive 42');
    await expect(page.getByRole('alert')).toBeVisible();

    await auditer(page);
  });

  test("l'administration des comptes ne présente aucune violation WCAG 2.1 AA détectable", async ({
    page,
  }) => {
    await seConnecter(page, 'admin.demo', motDePasseDemo());
    await page.goto('/administration/comptes');
    await expect(page.getByRole('heading', { name: 'Comptes du cabinet' })).toBeVisible();
    await expect(page.getByRole('cell', { name: 'admin.demo' })).toBeVisible();

    await auditer(page);
  });

  test("le journal d'audit ne présente aucune violation WCAG 2.1 AA détectable", async ({
    page,
  }) => {
    await seConnecter(page, 'admin.demo', motDePasseDemo());
    await page.goto('/administration/journal');
    await expect(page.locator('tbody tr').first()).toBeVisible();
    await page.getByRole('button', { name: 'Vérifier l’intégrité' }).click();
    await expect(page.getByRole('status')).toBeVisible();

    await auditer(page);
  });

  test('le catalogue des actes ne présente aucune violation WCAG 2.1 AA détectable', async ({
    page,
  }) => {
    await seConnecter(page, 'admin.demo', motDePasseDemo());
    await page.goto('/catalogue');
    await expect(page.locator('tbody')).toContainText('DFCO001');
    await page.getByRole('button', { name: 'Nouvel acte' }).click();
    await page.getByRole('button', { name: 'Tarifs DFCO001' }).click();
    await expect(page.locator('#detail-acte')).toContainText('En vigueur');

    await auditer(page);
  });

  test('la liste et la fiche patient ne présentent aucune violation WCAG 2.1 AA détectable', async ({
    page,
  }) => {
    await seConnecter(page, 'dentiste.demo', motDePasseDemo());
    await page.goto('/patients');
    await expect(page.locator('tbody tr').first()).toBeVisible();
    await auditer(page);

    await page.locator('tbody a').first().click();
    await expect(page.getByRole('heading', { name: 'Allergies' })).toBeVisible();
    await auditer(page);
  });

  test('le schéma dentaire ne présente aucune violation WCAG 2.1 AA détectable', async ({
    page,
  }) => {
    await seConnecter(page, 'dentiste.demo', motDePasseDemo());
    await page.goto('/patients');
    await page.locator('tbody a').first().click();
    await page.getByRole('link', { name: 'Schéma dentaire' }).click();
    await expect(page.getByRole('heading', { name: 'Odontogramme' })).toBeVisible();
    await page.getByRole('button', { name: /^16 :/ }).click();
    await expect(page.getByRole('heading', { name: 'Nouveau constat' })).toBeVisible();
    await auditer(page);

    await page.getByRole('button', { name: 'Temporaire' }).click();
    await auditer(page);
  });
});
