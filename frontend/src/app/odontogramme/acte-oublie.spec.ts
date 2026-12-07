import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActeCatalogue } from '../catalogue/catalogue.service';
import { ActeOublie, OuvertureAjout } from './acte-oublie';

const URL_RDV = '/api/v1/patients/p1/rendez-vous/r1';

const OUVERT: OuvertureAjout = {
  possible: true,
  dateSoin: '2026-12-01',
  ouvertJusquAu: '2026-12-08T17:30:00Z',
  raison: null,
};

function acteCatalogue(code: string, porteSurDent: boolean): ActeCatalogue {
  return {
    id: code,
    code,
    libelle: `Acte fictif ${code}`,
    porteSurDent,
    invasif: false,
    actif: true,
    version: 0,
    tarifEnVigueur: { montant: 30, baseRemboursement: 23, debutValidite: '2020-01-01' },
    tarifs: [],
  } as unknown as ActeCatalogue;
}

async function stabiliser(fixture: ComponentFixture<unknown>): Promise<void> {
  await fixture.whenStable();
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
}

function saisir(element: HTMLElement, selecteur: string, valeur: string): void {
  const champ = element.querySelector<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>(
    selecteur,
  )!;
  champ.value = valeur;
  champ.dispatchEvent(new Event(champ instanceof HTMLSelectElement ? 'change' : 'input'));
}

function bouton(element: HTMLElement, texte: string): HTMLButtonElement {
  return [...element.querySelectorAll<HTMLButtonElement>('button')].find((b) =>
    b.textContent?.includes(texte),
  )!;
}

describe('ActeOublie', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ActeOublie],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function creer(ouverture: OuvertureAjout): Promise<ComponentFixture<ActeOublie>> {
    const fixture = TestBed.createComponent(ActeOublie);
    fixture.componentRef.setInput('patientId', 'p1');
    fixture.componentRef.setInput('rendezVousId', 'r1');
    fixture.detectChanges();
    http.expectOne(`${URL_RDV}/ajout-acte`).flush(ouverture);
    await stabiliser(fixture);
    return fixture;
  }

  async function ouvrirFormulaire(fixture: ComponentFixture<ActeOublie>): Promise<HTMLElement> {
    const element = fixture.nativeElement as HTMLElement;
    bouton(element, 'Ajouter un acte oublié').click();
    http
      .expectOne('/api/v1/catalogue/actes')
      .flush([acteCatalogue('HBMD038', true), acteCatalogue('HBQK002', false)]);
    await stabiliser(fixture);
    return element;
  }

  it('ajoute un acte oublié sur une dent avec son motif', async () => {
    const fixture = await creer(OUVERT);
    const ajoutes: string[] = [];
    fixture.componentInstance.ajoute.subscribe((acte) => ajoutes.push(acte.id));
    const element = await ouvrirFormulaire(fixture);
    expect(element.textContent).toContain('facture initiale ne change pas');

    saisir(element, '#oubli-code', 'HBMD038');
    await stabiliser(fixture);
    saisir(element, '#oubli-dent', '36');
    element.querySelectorAll<HTMLInputElement>('.choix-faces input')[1].click();
    saisir(element, '#oubli-motif', '  Oubli de saisie  ');
    bouton(element, 'Ajouter l’acte').click();

    const requete = http.expectOne(`${URL_RDV}/actes-oublies`);
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({
      code: 'HBMD038',
      numeroDent: 36,
      faces: ['O'],
      motif: 'Oubli de saisie',
    });
    requete.flush({ id: 'a1', code: 'HBMD038' }, { status: 201, statusText: 'Created' });
    await stabiliser(fixture);

    expect(element.textContent).toContain('Acte HBMD038 ajouté');
    expect(element.querySelector('#formulaire-acte-oublie')).toBeNull();
    expect(ajoutes).toEqual(['a1']);
  });

  it('exige le motif et la dent avant tout envoi', async () => {
    const fixture = await creer(OUVERT);
    const element = await ouvrirFormulaire(fixture);
    saisir(element, '#oubli-code', 'HBMD038');
    await stabiliser(fixture);
    bouton(element, 'Ajouter l’acte').click();
    await stabiliser(fixture);
    http.expectNone(`${URL_RDV}/actes-oublies`);
    expect(element.textContent).toContain('Numéro FDI attendu');
    expect(element.textContent).toContain('Le motif compte de 3 à 300 caractères');
  });

  it('donne la raison quand l’ajout est impossible', async () => {
    const fixture = await creer({
      possible: false,
      dateSoin: '2026-11-20',
      ouvertJusquAu: '2026-11-27T17:30:00Z',
      raison: 'Le délai de 7 jours après la fin du rendez-vous est dépassé.',
    });
    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('délai de 7 jours');
    expect(bouton(element, 'Ajouter un acte oublié')).toBeUndefined();
  });

  it('affiche le message du serveur quand l’ajout est refusé', async () => {
    const fixture = await creer(OUVERT);
    const element = await ouvrirFormulaire(fixture);
    saisir(element, '#oubli-code', 'HBQK002');
    await stabiliser(fixture);
    saisir(element, '#oubli-motif', 'Oubli');
    bouton(element, 'Ajouter l’acte').click();
    http
      .expectOne(`${URL_RDV}/actes-oublies`)
      .flush(
        { detail: 'Seul le praticien du rendez-vous enregistre ses actes.' },
        { status: 422, statusText: 'Unprocessable Content' },
      );
    await stabiliser(fixture);
    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      'Seul le praticien du rendez-vous',
    );
  });
});
