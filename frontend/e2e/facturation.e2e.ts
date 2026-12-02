import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';
import { motDePasseDemo, seConnecter } from './outils';

/**
 * Facturation : accès par rôle, liste filtrable et accessibilité. Le parcours du rendez-vous au
 * paiement dépend de l'heure réelle du cabinet : il est couvert par F-014, et l'émission, les
 * paiements et les avoirs par FacturationIT sur l'application complète.
 */
test.describe('Facturation', () => {
  test('la secrétaire ouvre les factures à régler, puis toutes les factures', async ({ page }) => {
    await seConnecter(page, 'secretaire.demo', motDePasseDemo());
    await page.getByRole('link', { name: 'Facturation' }).first().click();

    await expect(page.getByRole('heading', { name: 'Facturation', level: 2 })).toBeVisible();
    const filtre = page.getByLabel('Seulement les factures à régler');
    await expect(filtre).toBeChecked();
    await expect(page.locator('#etat-factures')).not.toContainText('Recherche en cours');

    const requete = page.waitForRequest(
      (r) => r.url().includes('/api/v1/factures?') && r.url().includes('aRegler=false'),
    );
    await filtre.uncheck();
    await requete;
    await page.getByRole('searchbox', { name: 'Patient ou numéro de facture' }).fill('F-1999-');
    await expect(page.locator('#etat-factures')).toContainText('Aucune facture ne correspond.');

    const resultat = await new AxeBuilder({ page })
      .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
      .analyze();
    expect(resultat.violations).toEqual([]);
  });

  test('l’assistant n’a ni menu ni accès aux factures', async ({ page }) => {
    await seConnecter(page, 'assistant.demo', motDePasseDemo());
    await expect(page.getByRole('heading', { name: /^Bonjour/ })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Facturation' })).toHaveCount(0);

    await page.goto('/facturation');
    await expect(page.getByRole('heading', { name: /^Bonjour/ })).toBeVisible();
    expect((await page.request.get('/api/v1/factures')).status()).toBe(403);
  });
});
