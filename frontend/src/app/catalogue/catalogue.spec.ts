import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { SessionService, Utilisateur } from '../identite/session';
import { Catalogue } from './catalogue';
import { ActeCatalogue, dateCourte, euros } from './catalogue.service';

async function stabiliser(fixture: ComponentFixture<unknown>): Promise<void> {
  await fixture.whenStable();
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
}

const CONSULTATION: ActeCatalogue = {
  id: 'a1',
  code: 'DFCO001',
  libelle: 'Consultation de contrôle',
  porteSurDent: false,
  invasif: false,
  actif: true,
  version: 2,
  tarifEnVigueur: {
    id: 't1',
    montant: 30,
    baseRemboursement: 23,
    debutValidite: '2026-12-01',
    finValidite: '2026-12-31',
    periode: 'EN_VIGUEUR',
  },
  tarifs: [
    {
      id: 't1',
      montant: 30,
      baseRemboursement: 23,
      debutValidite: '2026-12-01',
      finValidite: '2026-12-31',
      periode: 'EN_VIGUEUR',
    },
    {
      id: 't2',
      montant: 32,
      baseRemboursement: 23,
      debutValidite: '2027-01-01',
      finValidite: null,
      periode: 'A_VENIR',
    },
  ],
};

const EXTRACTION: ActeCatalogue = {
  id: 'a2',
  code: 'DFEX001',
  libelle: 'Extraction d’une dent permanente',
  porteSurDent: true,
  invasif: true,
  actif: true,
  version: 0,
  tarifEnVigueur: CONSULTATION.tarifs[0],
  tarifs: [CONSULTATION.tarifs[0]],
};

describe('Catalogue des actes', () => {
  let http: HttpTestingController | undefined;
  const utilisateur = signal<Utilisateur | null>(null);

  async function ouvrir(role: Utilisateur['role']) {
    utilisateur.set({ role } as Utilisateur);
    await TestBed.configureTestingModule({
      imports: [Catalogue],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SessionService, useValue: { utilisateur } },
      ],
    }).compileComponents();
    const controleur = TestBed.inject(HttpTestingController);
    http = controleur;
    const fixture = TestBed.createComponent(Catalogue);
    fixture.detectChanges();
    http!.expectOne('/api/v1/catalogue/actes').flush([CONSULTATION, EXTRACTION]);
    await stabiliser(fixture);
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  afterEach(() => http?.verify());

  it('formate les montants et les dates à la française', () => {
    expect(euros(1100).replace(/\s/g, ' ')).toBe('1 100,00 €');
    expect(dateCourte('2027-01-01')).toBe('01/01/2027');
  });

  it('affiche les tarifs en lecture seule pour un soignant', async () => {
    const { fixture, element } = await ouvrir('DENTISTE');
    const tableau = element.querySelector('tbody')!.textContent!;
    expect(tableau).toContain('DFCO001');
    expect(tableau).toContain('au 01/01/2027');
    expect(tableau).toContain('Invasif');
    expect(element.textContent).not.toContain('Nouvel acte');

    element.querySelector<HTMLButtonElement>('.cellule-actions button')!.click();
    await stabiliser(fixture);
    expect(element.querySelector('#detail-acte')?.textContent).toContain('À venir');
    expect(element.querySelector('#formulaire-tarif')).toBeNull();
    expect(element.textContent).not.toContain('Retirer');
  });

  it('filtre par code ou libellé sans tenir compte des accents', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE');
    const recherche = element.querySelector<HTMLInputElement>('#recherche-acte')!;
    recherche.value = 'controle';
    recherche.dispatchEvent(new Event('input'));
    await stabiliser(fixture);
    expect(element.querySelectorAll('tbody tr')).toHaveLength(1);

    recherche.value = 'zzz';
    recherche.dispatchEvent(new Event('input'));
    await stabiliser(fixture);
    expect(element.textContent).toContain('Aucun acte ne correspond');
  });

  it('crée un acte avec son premier tarif pour l’administrateur', async () => {
    const { fixture, element } = await ouvrir('ADMIN');
    [...element.querySelectorAll<HTMLButtonElement>('button')]
      .find((bouton) => bouton.textContent?.includes('Nouvel acte'))!
      .click();
    await stabiliser(fixture);

    const saisir = (selecteur: string, valeur: string) => {
      const champ = element.querySelector<HTMLInputElement>(selecteur)!;
      champ.value = valeur;
      champ.dispatchEvent(new Event('input'));
    };
    saisir('#acte-code', 'dfco003');
    saisir('#acte-libelle', 'Consultation fictive');
    saisir('#acte-montant', '25,50');
    saisir('#acte-base', '30');
    element.querySelector<HTMLFormElement>('#formulaire-acte')!.dispatchEvent(new Event('submit'));
    await stabiliser(fixture);
    expect(element.textContent).toContain('La base ne dépasse pas le montant');
    http!.expectNone('/api/v1/catalogue/actes');

    saisir('#acte-base', '20');
    element.querySelector<HTMLFormElement>('#formulaire-acte')!.dispatchEvent(new Event('submit'));
    const requete = http!.expectOne({ method: 'POST', url: '/api/v1/catalogue/actes' });
    expect(requete.request.body).toMatchObject({
      code: 'DFCO003',
      libelle: 'Consultation fictive',
      tarif: { montant: 25.5, baseRemboursement: 20 },
    });
    requete.flush(CONSULTATION);
    await fixture.whenStable();
    http!.expectOne('/api/v1/catalogue/actes').flush([CONSULTATION]);
    await stabiliser(fixture);
    expect(element.textContent).toContain('Acte DFCO003 ajouté au catalogue.');
  });

  it('programme puis retire un tarif avec la version lue', async () => {
    const { fixture, element } = await ouvrir('ADMIN');
    element.querySelector<HTMLButtonElement>('.cellule-actions button')!.click();
    await stabiliser(fixture);

    const montant = element.querySelector<HTMLInputElement>('#tarif-montant')!;
    montant.value = '34';
    montant.dispatchEvent(new Event('input'));
    const base = element.querySelector<HTMLInputElement>('#tarif-base')!;
    base.value = '23';
    base.dispatchEvent(new Event('input'));
    element.querySelector<HTMLFormElement>('#formulaire-tarif')!.dispatchEvent(new Event('submit'));
    const ajout = http!.expectOne({ method: 'POST', url: '/api/v1/catalogue/actes/a1/tarifs' });
    expect(ajout.request.body).toMatchObject({ montant: 34, baseRemboursement: 23, version: 2 });
    ajout.flush(CONSULTATION);
    await fixture.whenStable();
    http!.expectOne('/api/v1/catalogue/actes').flush([CONSULTATION]);
    await stabiliser(fixture);

    const retirer = [...element.querySelectorAll<HTMLButtonElement>('#detail-acte button')].find(
      (bouton) => bouton.textContent?.includes('Retirer'),
    )!;
    expect(retirer.textContent).toContain('01/01/2027');
    retirer.click();
    const retrait = http!.expectOne(
      (requete) =>
        requete.method === 'DELETE' && requete.url === '/api/v1/catalogue/actes/a1/tarifs/t2',
    );
    expect(retrait.request.params.get('version')).toBe('2');
    retrait.flush(
      { code: 'CATALOGUE_TARIF_COMMENCE', detail: 'Un tarif déjà en vigueur.' },
      {
        status: 422,
        statusText: 'Unprocessable',
      },
    );
    await fixture.whenStable();
    http!.expectOne('/api/v1/catalogue/actes').flush([CONSULTATION]);
    await stabiliser(fixture);
    expect(element.querySelector('[role="alert"]')).not.toBeNull();
  });
});
