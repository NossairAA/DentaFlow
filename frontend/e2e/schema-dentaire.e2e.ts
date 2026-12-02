import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';
import { motDePasseDemo, seConnecter, seDeconnecter, suffixe } from './outils';

test.describe('Schéma dentaire', () => {
  test('l’assistant saisit un constat, le dentiste le valide et l’état de la dent change', async ({
    page,
  }) => {
    const nom = `Schema${suffixe()}`;

    // Secrétariat : crée le dossier, sans accès au schéma dentaire.
    await seConnecter(page, 'secretaire.demo', motDePasseDemo());
    await page.goto('/patients');
    await page.getByRole('button', { name: 'Nouveau dossier' }).click();
    await page.getByLabel('Nom', { exact: true }).fill(nom);
    await page.getByLabel('Prénom', { exact: true }).fill('Lou');
    await page.getByLabel('Date de naissance').fill('1988-03-14');
    await page.getByRole('button', { name: 'Créer le dossier' }).click();
    await expect(page.getByRole('heading', { name: `Lou ${nom}` })).toBeVisible();
    const id = page.url().split('/').pop()!;
    await expect(page.getByRole('link', { name: 'Schéma dentaire' })).toHaveCount(0);
    expect((await page.request.get(`/api/v1/patients/${id}/schema-dentaire`)).status()).toBe(403);
    await seDeconnecter(page);

    // Assistant : constat à valider, l'état de la dent reste inconnu.
    await seConnecter(page, 'assistant.demo', motDePasseDemo());
    await page.goto(`/patients/${id}`);
    await page.getByRole('link', { name: 'Schéma dentaire' }).click();
    await expect(page.getByRole('heading', { name: 'Odontogramme' })).toBeVisible();
    await page.getByRole('button', { name: /^36 :/ }).click();
    await page.getByLabel('État constaté').selectOption('CARIEE');
    await page.getByLabel('Commentaire').fill('Face occlusale');
    await page.getByRole('button', { name: 'Enregistrer le constat' }).click();
    await expect(page.getByRole('status')).toContainText('après validation par un dentiste');
    await expect(page.getByRole('button', { name: /^36 :/ })).toHaveAccessibleName(
      /état non renseigné/,
    );
    await expect(page.getByRole('heading', { name: 'Constats à valider (1)' })).toBeVisible();
    await expect(page.getByRole('button', { name: /^Valider/ })).toHaveCount(0);
    await seDeconnecter(page);

    // Dentiste : valide le constat, la dent devient cariée.
    await seConnecter(page, 'dentiste.demo', motDePasseDemo());
    await page.goto(`/patients/${id}/schema-dentaire`);
    await page.getByRole('button', { name: 'Valider le constat de la dent 36' }).click();
    await expect(page.getByRole('status')).toContainText('Constat de la dent 36 validé.');
    await expect(page.getByRole('button', { name: /^36 :/ })).toHaveAccessibleName(
      '36 : première molaire inférieure gauche, cariée (Ca)',
    );
    // Une dent avec un état affiche son abréviation, reprise dans son nom accessible.
    const audit = await new AxeBuilder({ page })
      .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
      .analyze();
    expect(audit.violations).toEqual([]);
    await expect(page.getByRole('heading', { name: /Constats à valider/ })).toHaveCount(0);
    await expect(page.getByText('Les actes s’enregistrent pendant un rendez-vous')).toBeVisible();
  });
});
