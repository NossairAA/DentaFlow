import AxeBuilder from '@axe-core/playwright';
import { Page, expect, test } from '@playwright/test';
import { motDePasseDemo, seConnecter, suffixe } from './outils';

/**
 * Jour ouvré tiré au hasard entre trois semaines et neuf mois, avec une heure au quart d'heure : au
 * delà des deux semaines de l'agenda de démonstration, et sans collision probable d'une exécution à
 * l'autre sur le même praticien.
 */
function creneauLibre(): { jour: string; heure: string } {
  const date = new Date();
  date.setUTCDate(date.getUTCDate() + 21 + Math.floor(Math.random() * 250));
  while (date.getUTCDay() === 0 || date.getUTCDay() === 6) {
    date.setUTCDate(date.getUTCDate() + 1);
  }
  const quart = Math.floor(Math.random() * 38);
  const minutes = 9 * 60 + quart * 15;
  const heure = `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
  return { jour: date.toISOString().substring(0, 10), heure };
}

async function creerPatient(page: Page, nom: string, prenom: string) {
  await page.goto('/patients');
  await page.getByRole('button', { name: 'Nouveau dossier' }).click();
  await page.getByLabel('Nom', { exact: true }).fill(nom);
  await page.getByLabel('Prénom', { exact: true }).fill(prenom);
  await page.getByLabel('Date de naissance').fill('1990-06-15');
  await page.getByRole('button', { name: 'Créer le dossier' }).click();
  await expect(page.getByRole('heading', { name: `${prenom} ${nom}` })).toBeVisible();
}

/** Depuis la fiche ouverte, prend un rendez-vous au créneau donné. */
async function prendreRendezVous(page: Page, jour: string, heure: string) {
  await page.getByRole('link', { name: 'Nouveau rendez-vous' }).click();
  await expect(page.getByRole('heading', { name: 'Nouveau rendez-vous' })).toBeVisible();
  await expect(page.locator('.patient-choisi')).toBeVisible();
  await page.getByLabel('Date', { exact: true }).fill(jour);
  await page.getByLabel('Heure', { exact: true }).selectOption(heure);
  // Fauteuil explicite : le test d'administration crée et désactive des fauteuils en parallèle.
  await page.getByLabel('Fauteuil', { exact: true }).selectOption({ label: 'Fauteuil 1' });
  await page.getByRole('button', { name: 'Prendre le rendez-vous' }).click();
}

async function auditer(page: Page) {
  const resultat = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  expect(resultat.violations).toEqual([]);
}

test.describe('Agenda', () => {
  test('la secrétaire prend un rendez-vous, un doublon est refusé, l’annulation libère le créneau', async ({
    page,
  }) => {
    // Parcours long : deux dossiers créés, trois prises de rendez-vous et une annulation.
    test.setTimeout(90_000);
    const nom = `Agenda${suffixe()}`;
    const { jour, heure } = creneauLibre();
    await seConnecter(page, 'secretaire.demo', motDePasseDemo());
    await expect(page.getByRole('heading', { name: /^Bonjour/ })).toBeVisible();

    await creerPatient(page, nom, 'Alice');
    await prendreRendezVous(page, jour, heure);
    await expect(page.getByRole('status').filter({ hasText: 'Rendez-vous pris' })).toContainText(
      `à ${heure}`,
    );
    const bloc = (prenom: string) =>
      page.locator('.bloc-rdv').filter({ hasText: `${nom} ${prenom}` });
    await expect(bloc('Alice')).toContainText('Planifié');

    // Même praticien, même heure : la base refuse, le formulaire reste ouvert avec la cause.
    await creerPatient(page, nom, 'Bruno');
    await prendreRendezVous(page, jour, heure);
    await expect(page.getByRole('alert')).toContainText('déjà un rendez-vous sur ce créneau');

    // L'annulation libère le créneau.
    await page.goto(`/agenda?jour=${jour}`);
    await bloc('Alice').click();
    await page.getByRole('button', { name: 'Annuler le rendez-vous' }).click();
    await page.getByLabel('Décision du cabinet').check();
    await page.getByRole('button', { name: 'Confirmer l’annulation' }).click();
    await expect(page.getByRole('status').filter({ hasText: 'Rendez-vous annulé' })).toBeVisible();
    await expect(bloc('Alice')).toHaveCount(0);
    await page.getByRole('button', { name: /annulés ou manqués/ }).click();
    await expect(page.locator('#liste-liberes')).toContainText(`${nom} Alice`);

    await page.getByRole('link', { name: 'Patients', exact: true }).click();
    await page.getByLabel('Nom ou prénom').fill(nom);
    await page.getByRole('link', { name: `${nom} Bruno` }).click();
    await prendreRendezVous(page, jour, heure);
    await expect(page.getByRole('status').filter({ hasText: 'Rendez-vous pris' })).toBeVisible();
    await expect(bloc('Bruno')).toContainText('Planifié');

    await auditer(page);
  });

  test('la secrétaire déplace un rendez-vous en choisissant une place verte dans la grille', async ({
    page,
  }) => {
    test.setTimeout(60_000);
    const nom = `Deplacement${suffixe()}`;
    const { jour, heure } = creneauLibre();
    await seConnecter(page, 'secretaire.demo', motDePasseDemo());
    await expect(page.getByRole('heading', { name: /^Bonjour/ })).toBeVisible();
    await creerPatient(page, nom, 'Chloé');
    await prendreRendezVous(page, jour, heure);
    await expect(page.getByRole('status').filter({ hasText: 'Rendez-vous pris' })).toBeVisible();

    const bloc = page.locator('.bloc-rdv').filter({ hasText: `${nom} Chloé` });
    await bloc.click();
    await page.getByRole('button', { name: 'Déplacer', exact: true }).click();
    await expect(page.locator('.bandeau-deplacement')).toContainText('Déplacement en cours');
    await expect(page.locator('.case-libre')).toHaveCount(0);

    // Une place verte autre que l'heure actuelle : le praticien, le patient et un fauteuil y sont libres.
    const place = page.locator('.case-disponible').filter({ hasNotText: heure }).first();
    const nouvelleHeure = (await place.textContent())!.trim();
    await place.click();
    await expect(page.locator('.bloc-apercu')).toContainText('Nouvelle place');
    await expect(page.locator('.recapitulatif-deplacement')).toContainText(nouvelleHeure);
    await page.getByRole('button', { name: 'Confirmer le déplacement' }).click();

    await expect(page.getByRole('status').filter({ hasText: 'Rendez-vous déplacé' })).toContainText(
      nouvelleHeure,
    );
    await expect(page.locator('.bandeau-deplacement')).toHaveCount(0);
    await expect(bloc).toContainText(nouvelleHeure);

    await auditer(page);
  });

  test('la vue semaine se pilote au clavier et par le mini-calendrier', async ({ page }) => {
    await seConnecter(page, 'secretaire.demo', motDePasseDemo());
    await expect(page.getByRole('heading', { name: /^Bonjour/ })).toBeVisible();
    await page.getByRole('link', { name: 'Agenda', exact: true }).click();
    await expect(page.locator('.grille-agenda')).toBeVisible();

    await page.keyboard.press('s');
    await expect(page).toHaveURL(/vue=semaine/);
    await expect(page.getByRole('button', { name: 'Semaine', exact: true })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(page.locator('.grille-entete-numero')).toHaveCount(6);

    const titre = (await page.locator('#titre-periode').textContent())!.trim();
    await page.keyboard.press('ArrowRight');
    await expect(page.locator('#titre-periode')).not.toHaveText(titre);

    await page.locator('#titre-periode').click();
    await expect(page.getByRole('dialog', { name: 'Choisir un jour' })).toBeVisible();
    await auditer(page);
    await page.keyboard.press('Escape');
    await expect(page.getByRole('dialog', { name: 'Choisir un jour' })).toHaveCount(0);

    // Le dimanche, fermé, n'a pas de colonne : le jour courant se vérifie dans l'adresse.
    const aujourdhui = new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Paris' }).format(
      new Date(),
    );
    await page.keyboard.press('t');
    await expect(page).toHaveURL(new RegExp(`jour=${aujourdhui}`));
    await page.keyboard.press('j');
    await expect(page).toHaveURL(/vue=jour/);
    await expect(page.locator('.grille-entete-numero')).toHaveCount(0);
  });

  test('l’administrateur gère les fauteuils sans accéder aux rendez-vous', async ({ page }) => {
    await seConnecter(page, 'admin.demo', motDePasseDemo());
    await expect(page.getByRole('heading', { name: /^Bonjour/ })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Agenda', exact: true })).toHaveCount(0);
    expect((await page.request.get('/api/v1/agenda/rendez-vous?jour=2027-03-02')).status()).toBe(
      403,
    );

    await page.getByRole('link', { name: 'Praticiens et fauteuils' }).first().click();
    // Attend les données : une saisie faite avant l'initialisation du formulaire serait effacée.
    await expect(page.getByRole('table', { name: 'Praticiens du cabinet' })).toBeVisible();
    const libelle = `Essai ${suffixe()}`;
    await page.getByLabel('Libellé').fill(libelle);
    await page.getByRole('button', { name: 'Ajouter le fauteuil' }).click();
    await expect(page.getByRole('status')).toContainText('Fauteuil ajouté.');
    const ligne = page.locator('.entree').filter({ hasText: libelle });
    await ligne.getByRole('button', { name: /Désactiver/ }).click();
    await expect(ligne).toContainText('Désactivé');

    await auditer(page);
  });
});
