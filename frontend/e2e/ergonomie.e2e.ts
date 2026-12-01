import AxeBuilder from '@axe-core/playwright';
import { Page, expect, test } from '@playwright/test';
import { motDePasseDemo, seConnecter } from './outils';

/**
 * Audit axe-core des écrans patients sur grand et petit écran, avec le compte assistant qui ne
 * demande pas de double authentification. Couvre la recherche pendant la frappe, les erreurs par
 * champ, le menu replié et la fiche en lecture puis en édition.
 */
async function auditer(page: Page, etape: string) {
  const resultat = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  expect(resultat.violations, etape).toEqual([]);
}

for (const taille of [
  { nom: 'bureau', width: 1280, height: 900 },
  { nom: 'mobile', width: 375, height: 812 },
]) {
  test(`les écrans patients ne présentent aucune violation WCAG 2.1 AA, ${taille.nom}`, async ({
    page,
  }) => {
    await page.setViewportSize(taille);
    await seConnecter(page, 'assistant.demo', motDePasseDemo());
    await expect(page.getByRole('heading', { name: /^Bonjour/ })).toBeVisible();
    await page.goto('/patients');
    await expect(page.locator('tbody tr').first()).toBeVisible();
    await auditer(page, 'liste');

    await page.getByLabel('Nom ou prénom').fill('fic');
    await expect(page.getByRole('status')).toHaveText('1 dossier');
    await auditer(page, 'recherche');

    await page.getByRole('button', { name: 'Nouveau dossier' }).click();
    await page.getByRole('button', { name: 'Créer le dossier' }).click();
    await expect(page.locator('.erreur-champ')).toHaveCount(3);
    await auditer(page, 'création en erreur');

    if (taille.nom === 'mobile') {
      await page.getByRole('button', { name: 'Menu' }).click();
      await auditer(page, 'menu ouvert');
      await page.getByRole('button', { name: 'Menu' }).click();
    }

    await page.getByRole('link', { name: /Fictif/ }).click();
    await expect(page.getByRole('heading', { name: 'Allergies' })).toBeVisible();
    await auditer(page, 'fiche');
    await page.getByRole('button', { name: 'Modifier' }).click();
    await auditer(page, 'fiche en édition');
  });
}
