import { expect, test } from '@playwright/test';
import { motDePasseDemo, seConnecter, seDeconnecter, suffixe } from './outils';

test.describe('Connexion et comptes', () => {
  test('refuse des identifiants inconnus avec un message neutre', async ({ page }) => {
    await seConnecter(page, 'inconnu.demo', 'Phrase de passe fictive 42');

    await expect(page.getByRole('alert')).toHaveText(
      'Identifiant ou mot de passe incorrect, ou compte temporairement verrouillé.',
    );
    await expect(page.getByLabel('Mot de passe')).toHaveValue('');
    await expect(page).toHaveURL('/connexion');
  });

  test('connecte le dentiste de démonstration puis le déconnecte', async ({ page, context }) => {
    const motDePasse = motDePasseDemo();

    await seConnecter(page, 'dentiste.demo', motDePasse);

    await expect(page).toHaveURL('/');
    await expect(page.getByRole('heading', { name: 'Bonjour Dr Claire Fictive' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Comptes', exact: true })).toHaveCount(0);
    const session = (await context.cookies()).find((c) => c.name === 'DENTAFLOW_SESSION');
    expect(session?.httpOnly).toBe(true);
    expect(session?.sameSite).toBe('Lax');

    await seDeconnecter(page);
    await page.goto('/');
    await expect(page).toHaveURL('/connexion?retour=%2F');
  });

  test('un compte créé par l’administrateur choisit son mot de passe à la première connexion', async ({
    page,
  }) => {
    const motDePasse = motDePasseDemo();
    const identifiant = `e2e.${suffixe()}`;
    const provisoire = `Provisoire fictif ${suffixe()}`;
    const definitif = `Definitif fictif ${suffixe()}`;

    await seConnecter(page, 'admin.demo', motDePasse);
    await page.getByRole('link', { name: 'Comptes', exact: true }).click();
    await expect(page).toHaveURL('/administration/comptes');
    // Angular insère le DOM avant de lier le formulaire : une saisie trop tôt serait effacée.
    await expect(page.getByRole('cell', { name: 'admin.demo' })).toBeVisible();
    await page.getByLabel('Identifiant').fill(identifiant);
    await page.getByLabel('Nom affiché').fill('Compte Fictif E2E');
    await page.getByLabel('Rôle', { exact: true }).selectOption('SECRETAIRE');
    await page.getByLabel('Mot de passe provisoire').fill(provisoire);
    await page.getByRole('button', { name: 'Créer le compte' }).click();
    await expect(page.getByRole('status')).toContainText(`Compte ${identifiant} créé.`);
    await seDeconnecter(page);

    await seConnecter(page, identifiant, provisoire);
    await expect(page).toHaveURL('/mot-de-passe');
    await expect(
      page.getByRole('heading', { name: 'Choisissez votre mot de passe' }),
    ).toBeVisible();
    await page.getByLabel('Mot de passe actuel').fill(provisoire);
    await page.getByLabel('Nouveau mot de passe', { exact: true }).fill(definitif);
    await page.getByLabel('Confirmation du nouveau mot de passe').fill(definitif);
    await page.getByRole('button', { name: 'Enregistrer' }).click();

    await expect(page).toHaveURL('/');
    await expect(page.getByRole('heading', { name: 'Bonjour Compte Fictif E2E' })).toBeVisible();
  });

  test('l’administration des comptes est refusée aux autres rôles', async ({ page }) => {
    const motDePasse = motDePasseDemo();

    await seConnecter(page, 'secretaire.demo', motDePasse);
    await expect(page).toHaveURL('/');
    await page.goto('/administration/comptes');

    await expect(page).toHaveURL('/');
    const reponse = await page.request.get('/api/v1/comptes');
    expect(reponse.status()).toBe(403);
    expect(await reponse.json()).toMatchObject({ code: 'IDENTITE_ACCES_REFUSE' });
  });
});
