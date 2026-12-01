import AxeBuilder from '@axe-core/playwright';
import { Page, expect, test } from '@playwright/test';
import {
  codeTotpLibre,
  motDePasseDemo,
  secretTotpDemo,
  seConnecter,
  seDeconnecter,
  suffixe,
} from './outils';

async function auditer(page: Page) {
  const resultat = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  expect(resultat.violations).toEqual([]);
}

test.describe('Double authentification', () => {
  test('le dentiste de démonstration donne un code après son mot de passe', async ({ page }) => {
    const motDePasse = motDePasseDemo();
    secretTotpDemo();

    await page.goto('/connexion');
    await page.getByLabel('Identifiant').fill('dentiste.demo');
    await page.getByLabel('Mot de passe').fill(motDePasse);
    await page.getByRole('button', { name: 'Se connecter' }).click();

    await expect(page.getByRole('heading', { name: 'Vérification en deux étapes' })).toBeVisible();
    await expect(page.getByLabel('Code de vérification')).toHaveAttribute(
      'autocomplete',
      'one-time-code',
    );
    await auditer(page);
    const etat = await page.request.get('/api/v1/session');
    expect(await etat.json()).toEqual({
      authentifie: false,
      etape: 'MFA_A_VERIFIER',
      utilisateur: null,
    });

    await page.getByLabel('Code de vérification').fill('000000');
    await page.getByRole('button', { name: 'Vérifier' }).click();
    await expect(page.getByRole('alert')).toHaveText(
      'Code de vérification incorrect ou déjà utilisé.',
    );
  });

  test('un compte active la double authentification puis se connecte avec un code de secours', async ({
    page,
  }) => {
    const motDePasseAdmin = motDePasseDemo();
    const identifiant = `e2e.${suffixe()}`;
    const provisoire = `Provisoire fictif ${suffixe()}`;
    const definitif = `Definitif fictif ${suffixe()}`;

    await seConnecter(page, 'admin.demo', motDePasseAdmin);
    await page.getByRole('link', { name: 'Comptes', exact: true }).click();
    await expect(page.getByRole('cell', { name: 'admin.demo' })).toBeVisible();
    await page.getByLabel('Identifiant').fill(identifiant);
    await page.getByLabel('Nom affiché').fill('Assistant Fictif MFA');
    await page.getByLabel('Rôle', { exact: true }).selectOption('ASSISTANT');
    await page.getByLabel('Mot de passe provisoire').fill(provisoire);
    await page.getByRole('button', { name: 'Créer le compte' }).click();
    await expect(page.getByRole('status')).toContainText(`Compte ${identifiant} créé.`);
    await seDeconnecter(page);

    await seConnecter(page, identifiant, provisoire);
    await page.getByLabel('Mot de passe actuel').fill(provisoire);
    await page.getByLabel('Nouveau mot de passe', { exact: true }).fill(definitif);
    await page.getByLabel('Confirmation du nouveau mot de passe').fill(definitif);
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(page).toHaveURL('/');

    await page.getByRole('link', { name: 'Double authentification' }).click();
    await expect(page).toHaveURL('/securite');
    await page.getByRole('button', { name: 'Activer la double authentification' }).click();
    await expect(
      page.getByRole('img', {
        name: 'QR code à scanner avec votre application d’authentification',
      }),
    ).toBeVisible();
    await auditer(page);
    const secret = (await page.locator('.secret-totp').textContent()) ?? '';
    test.setTimeout(test.info().timeout + 60_000);
    await page.getByLabel('Code de vérification').fill(await codeTotpLibre(identifiant, secret));
    await page.getByRole('button', { name: 'Confirmer l’activation' }).click();

    const codes = page.getByRole('list', { name: 'Codes de secours' }).getByRole('listitem');
    await expect(codes).toHaveCount(10);
    const codeDeSecours = (await codes.first().textContent())!.trim();
    await page.getByRole('button', { name: 'J’ai conservé mes codes' }).click();
    await expect(page.getByText('Codes de secours restants : 10')).toBeVisible();
    await seDeconnecter(page);

    await page.getByLabel('Identifiant').fill(identifiant);
    await page.getByLabel('Mot de passe').fill(definitif);
    await page.getByRole('button', { name: 'Se connecter' }).click();
    await page.getByRole('button', { name: 'Utiliser un code de secours' }).click();
    await page.getByLabel('Code de secours').fill(codeDeSecours.toLowerCase());
    await page.getByRole('button', { name: 'Vérifier' }).click();

    await expect(page).toHaveURL('/');
    await expect(page.getByRole('heading', { name: 'Bonjour Assistant Fictif MFA' })).toBeVisible();
  });
});
