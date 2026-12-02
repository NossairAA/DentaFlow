import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ActeCatalogue } from '../catalogue/catalogue.service';
import { SessionService, Utilisateur } from '../identite/session';
import { DossierMedical } from '../patients/patients.service';
import { SchemaDentairePage, numeroFdiValide } from './schema-dentaire';
import {
  ActeRealise,
  DENTURE_PERMANENTE,
  DENTURE_TEMPORAIRE,
  SchemaDentaire,
  nomDent,
} from './schema-dentaire.service';

async function stabiliser(fixture: ComponentFixture<unknown>): Promise<void> {
  await fixture.whenStable();
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
}

const URL = '/api/v1/patients/p1';

const OBTURATION: ActeCatalogue = {
  id: 'a1',
  code: 'DFOB002',
  libelle: 'Obturation de deux faces',
  porteSurDent: true,
  invasif: true,
  actif: true,
  version: 0,
  tarifEnVigueur: {
    id: 't1',
    montant: 70,
    baseRemboursement: 45.38,
    debutValidite: '2026-12-01',
    finValidite: null,
    periode: 'EN_VIGUEUR',
  },
  tarifs: [],
};

const CONSULTATION: ActeCatalogue = {
  ...OBTURATION,
  id: 'a2',
  code: 'DFCO001',
  libelle: 'Consultation de contrôle',
  porteSurDent: false,
  invasif: false,
};

function acte(id: string, auteurId: string, annule = false): ActeRealise {
  return {
    id,
    nature: 'REALISE',
    rendezVousId: 'r1',
    numeroDent: 36,
    faces: 'MO',
    code: 'DFOB002',
    libelle: 'Obturation de deux faces',
    invasif: true,
    montant: 70,
    baseRemboursement: 45.38,
    dateActe: '2026-12-02',
    acteAnnuleId: null,
    motifAnnulation: null,
    auteurId,
    auteurNom: 'Dr Fictif',
    enregistreLe: '2026-12-02T09:10:00Z',
    annule,
  };
}

function schema(partiel: Partial<SchemaDentaire> = {}): SchemaDentaire {
  return {
    patient: { nom: 'Fictif', prenom: 'Camille', dateNaissance: '1990-06-12' },
    archive: false,
    dents: [{ numero: 36, etat: 'CARIEE' }],
    constats: [
      {
        id: 'c1',
        numeroDent: 11,
        etat: 'FRACTUREE',
        commentaire: null,
        statut: 'A_VALIDER',
        auteurNom: 'Assistant Fictif',
        saisiLe: '2026-12-02T08:00:00Z',
        traiteParNom: null,
        traiteLe: null,
        motifRejet: null,
      },
    ],
    actes: [],
    seanceEnCours: null,
    ...partiel,
  };
}

const SANS_CONSENTEMENT: DossierMedical = { antecedents: [], allergies: [], consentements: [] };

describe('Schéma dentaire', () => {
  let http: HttpTestingController;
  const utilisateur = signal<Utilisateur | null>(null);

  async function ouvrir(
    role: Utilisateur['role'],
    donnees: SchemaDentaire,
    catalogue: ActeCatalogue[] | null = null,
  ) {
    utilisateur.set({ id: 'moi', role } as Utilisateur);
    await TestBed.configureTestingModule({
      imports: [SchemaDentairePage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: SessionService, useValue: { utilisateur } },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(SchemaDentairePage);
    fixture.componentRef.setInput('id', 'p1');
    fixture.detectChanges();
    http.expectOne(`${URL}/schema-dentaire`).flush(donnees);
    await stabiliser(fixture);
    if (catalogue) {
      http.expectOne('/api/v1/catalogue/actes').flush(catalogue);
      await stabiliser(fixture);
    }
    http.expectOne(`${URL}/dossier-medical`).flush(SANS_CONSENTEMENT);
    await stabiliser(fixture);
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  function dent(element: HTMLElement, numero: number): HTMLButtonElement {
    return [...element.querySelectorAll<HTMLButtonElement>('button.dent')].find(
      (bouton) => bouton.querySelector('.dent-numero')!.textContent!.trim() === String(numero),
    )!;
  }

  afterEach(() => http?.verify());

  it('place les dents en notation FDI, vues du praticien', () => {
    expect(DENTURE_PERMANENTE.haut).toEqual([
      18, 17, 16, 15, 14, 13, 12, 11, 21, 22, 23, 24, 25, 26, 27, 28,
    ]);
    expect(DENTURE_PERMANENTE.bas.slice(0, 2)).toEqual([48, 47]);
    expect(DENTURE_PERMANENTE.bas.slice(-2)).toEqual([37, 38]);
    expect(DENTURE_TEMPORAIRE.haut).toEqual([55, 54, 53, 52, 51, 61, 62, 63, 64, 65]);
    expect(DENTURE_TEMPORAIRE.bas).toEqual([85, 84, 83, 82, 81, 71, 72, 73, 74, 75]);
    expect(nomDent(36)).toBe('36 : première molaire inférieure gauche');
    expect(nomDent(51)).toBe('51 : incisive centrale temporaire supérieure droite');
    expect(numeroFdiValide(48)).toBe(true);
    expect(numeroFdiValide(85)).toBe(true);
    expect(numeroFdiValide(19)).toBe(false);
    expect(numeroFdiValide(56)).toBe(false);
  });

  it('affiche les deux dentures avec l’état de chaque dent', async () => {
    const { fixture, element } = await ouvrir('ASSISTANT', schema());

    expect(element.querySelectorAll('button.dent')).toHaveLength(32);
    expect(dent(element, 36).getAttribute('data-etat')).toBe('CARIEE');
    expect(dent(element, 36).getAttribute('aria-label')).toBe(
      '36 : première molaire inférieure gauche, cariée (Ca)',
    );
    expect(dent(element, 11).getAttribute('aria-label')).toContain('état non renseigné');

    element.querySelectorAll<HTMLButtonElement>('.segment-bouton')[1].click();
    await stabiliser(fixture);
    expect(element.querySelectorAll('button.dent')).toHaveLength(20);
  });

  it('dessine chaque dent de profil et en vue occlusale, groupée par arcade et quadrant', async () => {
    const { element } = await ouvrir('ASSISTANT', schema());

    const arcades = element.querySelectorAll('.arcade[role="group"]');
    expect([...arcades].map((arcade) => arcade.getAttribute('aria-labelledby'))).toEqual([
      'titre-maxillaire',
      'titre-mandibule',
    ]);
    expect(element.querySelector('#quadrant-1')!.textContent).toContain('Quadrant 1, haut droit');
    expect(element.querySelector('#quadrant-3')!.textContent).toContain('Quadrant 3, bas gauche');
    const molaire = dent(element, 36);
    expect(molaire.querySelector('svg.dent-profil')).not.toBeNull();
    expect(molaire.querySelector('svg.dent-occlusale')).not.toBeNull();
    // L'abréviation est à côté du bouton : son texte visible « 36 » ouvre son nom (WCAG 2.5.3).
    expect(molaire.textContent!.trim()).toBe('36');
    expect(molaire.closest('li')!.querySelector('.dent-etat')!.textContent!.trim()).toBe('Ca');
    expect(molaire.closest('li')!.getAttribute('data-gabarit')).toBe('p6');
    // La légende montre les huit états avec leur dessin, sans bouton supplémentaire.
    expect(element.querySelectorAll('.legende-etats li svg')).toHaveLength(8);
  });

  it('affiche la dent choisie dans le panneau, puis le referme', async () => {
    const { fixture, element } = await ouvrir('DENTISTE', schema());
    expect(element.querySelector('#titre-dent')!.textContent).toContain('Dent choisie');

    dent(element, 36).click();
    await stabiliser(fixture);
    expect(element.querySelector('#titre-dent')!.textContent!.trim()).toBe('Dent 36');
    expect(element.textContent).toContain('Première molaire inférieure gauche');
    expect(element.querySelector('.apercu-dent')!.getAttribute('data-etat')).toBe('CARIEE');
    expect(dent(element, 36).getAttribute('aria-pressed')).toBe('true');

    [...element.querySelectorAll<HTMLButtonElement>('button')]
      .find((bouton) => bouton.textContent!.trim() === 'Fermer')!
      .click();
    await stabiliser(fixture);
    expect(element.querySelector('#titre-dent')!.textContent).toContain('Dent choisie');
  });

  it('laisse l’assistant saisir un constat à valider, sans valider ni enregistrer d’acte', async () => {
    const { fixture, element } = await ouvrir('ASSISTANT', schema());
    expect(element.textContent).toContain('Constats à valider (1)');
    expect(element.textContent).not.toContain('Valider');
    expect(element.querySelector('#formulaire-acte')).toBeNull();

    dent(element, 46).click();
    await stabiliser(fixture);
    expect(element.textContent).toContain('après validation par un dentiste');
    const etat = element.querySelector<HTMLSelectElement>('#constat-etat')!;
    etat.value = 'OBTUREE';
    etat.dispatchEvent(new Event('change'));
    element
      .querySelector<HTMLFormElement>('#formulaire-constat')!
      .dispatchEvent(new Event('submit'));
    await stabiliser(fixture);

    const requete = http.expectOne(`${URL}/constats`);
    expect(requete.request.body).toEqual({ numeroDent: 46, etat: 'OBTUREE', commentaire: null });
    requete.flush({});
    await stabiliser(fixture);
    http.expectOne(`${URL}/schema-dentaire`).flush(schema());
    await stabiliser(fixture);
    expect(element.textContent).toContain('Il sera pris en compte après validation');
  });

  it('laisse le dentiste valider ou rejeter un constat avec un motif', async () => {
    const { fixture, element } = await ouvrir('DENTISTE', schema());

    const rejeter = [...element.querySelectorAll<HTMLButtonElement>('button')].find((bouton) =>
      bouton.textContent!.trim().startsWith('Rejeter'),
    )!;
    rejeter.click();
    await stabiliser(fixture);
    const motif = element.querySelector<HTMLInputElement>('#motif')!;
    motif.value = 'Dent saine';
    motif.dispatchEvent(new Event('input'));
    element.querySelector<HTMLFormElement>('#formulaire-motif')!.dispatchEvent(new Event('submit'));
    await stabiliser(fixture);

    const requete = http.expectOne(`${URL}/constats/c1/rejet`);
    expect(requete.request.body).toEqual({ motif: 'Dent saine' });
    requete.flush({});
    await stabiliser(fixture);
    http.expectOne(`${URL}/schema-dentaire`).flush(schema({ constats: [] }));
    await stabiliser(fixture);
    expect(element.textContent).not.toContain('Constats à valider');
  });

  it('enregistre un acte sur la dent choisie et avertit sans consentement', async () => {
    const seance = {
      rendezVousId: 'r1',
      nomPraticien: 'Dr Fictif',
      debut: '2026-12-02T09:00:00Z',
      praticienConnecte: true,
    };
    const { fixture, element } = await ouvrir('DENTISTE', schema({ seanceEnCours: seance }), [
      OBTURATION,
      CONSULTATION,
    ]);

    dent(element, 36).click();
    await stabiliser(fixture);
    const code = element.querySelector<HTMLSelectElement>('#acte-code')!;
    code.value = 'DFOB002';
    code.dispatchEvent(new Event('change'));
    await stabiliser(fixture);
    expect(element.querySelector<HTMLInputElement>('#acte-dent')!.value).toBe('36');
    expect(element.textContent).toContain('aucun consentement en vigueur');
    const faces = element.querySelectorAll<HTMLInputElement>('.choix-faces input');
    faces[0].click();
    faces[1].click();
    element.querySelector<HTMLFormElement>('#formulaire-acte')!.dispatchEvent(new Event('submit'));
    await stabiliser(fixture);

    const requete = http.expectOne(`${URL}/actes`);
    expect(requete.request.body).toEqual({
      rendezVousId: 'r1',
      code: 'DFOB002',
      numeroDent: 36,
      faces: ['M', 'O'],
    });
    requete.flush({});
    await stabiliser(fixture);
    http.expectOne(`${URL}/schema-dentaire`).flush(schema({ seanceEnCours: seance }));
    await stabiliser(fixture);
    expect(element.textContent).toContain('Acte enregistré au tarif du jour.');
  });

  it('exige une dent valide pour un acte qui porte sur une dent', async () => {
    const seance = {
      rendezVousId: 'r1',
      nomPraticien: 'Dr Fictif',
      debut: '2026-12-02T09:00:00Z',
      praticienConnecte: true,
    };
    const { fixture, element } = await ouvrir('DENTISTE', schema({ seanceEnCours: seance }), [
      OBTURATION,
    ]);
    const code = element.querySelector<HTMLSelectElement>('#acte-code')!;
    code.value = 'DFOB002';
    code.dispatchEvent(new Event('change'));
    await stabiliser(fixture);
    element.querySelector<HTMLFormElement>('#formulaire-acte')!.dispatchEvent(new Event('submit'));
    await stabiliser(fixture);
    expect(element.textContent).toContain('Cet acte porte sur une dent');

    const numero = element.querySelector<HTMLInputElement>('#acte-dent')!;
    numero.value = '19';
    numero.dispatchEvent(new Event('input'));
    await stabiliser(fixture);
    expect(element.textContent).toContain('Numéro FDI attendu');
  });

  it('ne propose l’annulation que pour les actes de l’auteur pendant la séance', async () => {
    const seance = {
      rendezVousId: 'r1',
      nomPraticien: 'Dr Fictif',
      debut: '2026-12-02T09:00:00Z',
      praticienConnecte: true,
    };
    const { element } = await ouvrir(
      'DENTISTE',
      schema({
        seanceEnCours: seance,
        actes: [acte('x1', 'moi'), acte('x2', 'autre'), acte('x3', 'moi', true)],
      }),
      [OBTURATION],
    );

    const lignes = element.querySelectorAll('tbody tr');
    expect(lignes).toHaveLength(3);
    expect(lignes[0].textContent).toContain('Annuler');
    expect(lignes[1].textContent).not.toContain('Annuler');
    expect(lignes[2].textContent).toContain('Annulé');
    expect(lignes[2].querySelector('button')).toBeNull();
  });

  it('indique sans séance que les actes se saisissent pendant un rendez-vous', async () => {
    const { element } = await ouvrir('DENTISTE', schema({ archive: true }));
    expect(element.textContent).toContain('Dossier archivé');
    expect(element.textContent).toContain('pendant un rendez-vous commencé');
    expect(element.textContent).not.toContain('Valider');
  });
});
