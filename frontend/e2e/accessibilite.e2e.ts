import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';

/** Audit automatique axe-core sur les critères WCAG 2.1 niveaux A et AA. */
test.describe('Accessibilité', () => {
  test("la page d'accueil ne présente aucune violation WCAG 2.1 AA détectable", async ({
    page,
  }) => {
    await page.goto('/');
    await expect(page.getByText(/API disponible/)).toBeVisible();

    const resultat = await new AxeBuilder({ page })
      .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
      .analyze();

    expect(resultat.violations).toEqual([]);
  });
});
