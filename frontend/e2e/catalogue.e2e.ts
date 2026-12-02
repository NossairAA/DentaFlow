import { expect, test } from '@playwright/test';
import { motDePasseDemo, seConnecter } from './outils';

/** Code fictif tiré au hasard : quatre lettres puis trois chiffres, unique d'une exécution à l'autre. */
function codeAuHasard(): string {
  const lettres = Array.from({ length: 3 }, () =>
    String.fromCharCode(65 + Math.floor(Math.random() * 26)),
  ).join('');
  return `Y${lettres}${String(Math.floor(Math.random() * 1000)).padStart(3, '0')}`;
}

test.describe('Catalogue des actes', () => {
  test('une secrétaire consulte le catalogue sans pouvoir le modifier', async ({ page }) => {
    await seConnecter(page, 'secretaire.demo', motDePasseDemo());
    await page.getByRole('link', { name: 'Catalogue' }).first().click();

    await expect(page.getByRole('heading', { name: 'Catalogue des actes' })).toBeVisible();
    await expect(page.locator('tbody')).toContainText('DFCO001');
    await expect(page.getByRole('button', { name: 'Nouvel acte' })).toHaveCount(0);

    await page.getByRole('searchbox', { name: 'Code ou libellé' }).fill('detartrage');
    await expect(page.locator('tbody tr')).toHaveCount(1);
    await expect(page.locator('tbody')).toContainText('Détartrage');
  });

  test('l’administrateur crée un acte, programme un tarif puis le retire', async ({ page }) => {
    const code = codeAuHasard();
    await seConnecter(page, 'admin.demo', motDePasseDemo());
    await page.getByRole('link', { name: 'Catalogue' }).first().click();

    await page.getByRole('button', { name: 'Nouvel acte' }).click();
    await page.getByLabel('Code', { exact: true }).fill(code);
    await page.getByLabel('Libellé', { exact: true }).fill('Acte fictif de bout en bout');
    await page.getByLabel('Montant en euros').fill('42,50');
    await page.getByLabel('Base de remboursement').fill('20');
    await page.getByRole('button', { name: 'Ajouter l’acte' }).click();
    await expect(page.getByRole('status')).toContainText(`Acte ${code} ajouté au catalogue.`);

    await page.getByRole('searchbox', { name: 'Code ou libellé' }).fill(code);
    await page.getByRole('button', { name: `Tarifs ${code}` }).click();
    const detail = page.locator('#detail-acte');
    await detail.getByLabel('Montant en euros').fill('45');
    await detail.getByLabel('Base de remboursement').fill('20');
    await detail.getByRole('button', { name: 'Programmer le tarif' }).click();
    await expect(page.getByRole('status')).toContainText('Nouveau tarif');
    await expect(detail.locator('tbody tr')).toHaveCount(2);
    await expect(detail).toContainText('À venir');

    await detail.getByRole('button', { name: /^Retirer/ }).click();
    await expect(page.getByRole('status')).toContainText('retiré');
    await expect(detail.locator('tbody tr')).toHaveCount(1);
    await expect(detail).toContainText('sans date de fin');
  });
});
