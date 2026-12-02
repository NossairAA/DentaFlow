import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { FacturePage } from './facture';
import { Factures } from './factures';
import { FacturesPatient } from './factures-patient';
import { Facture, ResumeFacture, montantPourSaisie, montantSaisi } from './facturation.service';
import {
  DELAI_RECHERCHE_FACTURE,
  LienFactureRendezVous,
  TENTATIVES_RECHERCHE_FACTURE,
} from './lien-facture-rendez-vous';

async function stabiliser(fixture: ComponentFixture<unknown>): Promise<void> {
  await fixture.whenStable();
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
}

const RESUME: ResumeFacture = {
  id: 'f1',
  numero: 'F-2026-000042',
  patientId: 'p1',
  patientNom: 'Lefèvre',
  patientPrenom: 'Élodie',
  praticienNom: 'Dr Fictif',
  rendezVousId: 'r1',
  dateSoin: '2026-12-02',
  emiseLe: '2026-12-02T10:30:00Z',
  montantTotal: 100,
  partPatient: 58.97,
  resteDu: 58.97,
  etat: 'EMISE',
};

const FACTURE: Facture = {
  ...RESUME,
  tauxPriseEnCharge: 0.6,
  partPriseEnCharge: 41.03,
  totalPaiements: 0,
  totalAvoirs: 0,
  lignes: [
    {
      code: 'DFOB002',
      libelle: 'Obturation de deux faces',
      numeroDent: 36,
      dateActe: '2026-12-02',
      montant: 70,
      baseRemboursement: 45.38,
      partPriseEnCharge: 27.23,
    },
    {
      code: 'DFCO001',
      libelle: 'Consultation de contrôle',
      numeroDent: null,
      dateActe: '2026-12-02',
      montant: 30,
      baseRemboursement: 23,
      partPriseEnCharge: 13.8,
    },
  ],
  paiements: [],
  avoirs: [],
};

const PAYEE_EN_PARTIE: Facture = {
  ...FACTURE,
  totalPaiements: 20,
  resteDu: 38.97,
  etat: 'PARTIELLEMENT_PAYEE',
  paiements: [
    {
      id: 'pa1',
      montant: 20,
      mode: 'CARTE',
      auteurNom: 'Secrétaire',
      recuLe: '2026-12-02T11:00:00Z',
    },
  ],
};

/** Laisse passer le délai entre deux recherches de facture, nul dans les tests. */
async function attendreRecherche(): Promise<void> {
  await new Promise((resolve) => setTimeout(resolve, 0));
  await new Promise((resolve) => setTimeout(resolve, 0));
}

function saisir(element: HTMLElement, selecteur: string, valeur: string): void {
  const champ = element.querySelector<HTMLInputElement | HTMLSelectElement>(selecteur)!;
  champ.value = valeur;
  champ.dispatchEvent(new Event(champ instanceof HTMLSelectElement ? 'change' : 'input'));
}

function bouton(element: HTMLElement, texte: string): HTMLButtonElement {
  return [...element.querySelectorAll<HTMLButtonElement>('button')].find((candidat) =>
    candidat.textContent?.includes(texte),
  )!;
}

describe('Facturation', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Factures, FacturePage, FacturesPatient, LienFactureRendezVous],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: DELAI_RECHERCHE_FACTURE, useValue: 0 },
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lit les montants saisis avec une virgule ou un point', () => {
    expect(montantSaisi(' 58,97 ')).toBe(58.97);
    expect(montantSaisi('20.5')).toBe(20.5);
    expect(montantPourSaisie(38.97)).toBe('38,97');
    expect(montantPourSaisie(5)).toBe('5,00');
  });

  describe('liste', () => {
    it('affiche par défaut les factures à régler, puis filtre par recherche', async () => {
      const fixture = TestBed.createComponent(Factures);
      fixture.detectChanges();
      const initiale = http.expectOne((requete) => requete.url === '/api/v1/factures');
      expect(initiale.request.params.get('aRegler')).toBe('true');
      expect(initiale.request.params.get('page')).toBe('0');
      expect(initiale.request.params.has('recherche')).toBe(false);
      initiale.flush({ elements: [RESUME], page: 0, taille: 20, total: 1 });
      await stabiliser(fixture);
      const element = fixture.nativeElement as HTMLElement;
      const ligne = element.querySelector('tbody tr')!.textContent!;
      expect(ligne).toContain('F-2026-000042');
      expect(ligne).toContain('Lefèvre');
      expect(ligne).toContain('À régler');
      expect(element.querySelector('#etat-factures')!.textContent).toContain('1 facture');

      saisir(element, '#recherche-facture', 'lef');
      await new Promise((resoudre) => setTimeout(resoudre, 350));
      const filtree = http.expectOne((requete) => requete.url === '/api/v1/factures');
      expect(filtree.request.params.get('recherche')).toBe('lef');
      filtree.flush({ elements: [], page: 0, taille: 20, total: 0 });
      await stabiliser(fixture);
      expect(element.textContent).toContain('Aucun reste dû');
    });
  });

  describe('détail', () => {
    async function ouvrir(facture: Facture) {
      const fixture = TestBed.createComponent(FacturePage);
      fixture.componentRef.setInput('id', facture.id);
      fixture.detectChanges();
      http.expectOne('/api/v1/factures/f1').flush(facture);
      await stabiliser(fixture);
      return { fixture, element: fixture.nativeElement as HTMLElement };
    }

    it('affiche les lignes figées, la prise en charge et le reste dû', async () => {
      const { element } = await ouvrir(FACTURE);
      expect(element.querySelector('h2')!.textContent).toContain('F-2026-000042');
      expect(element.querySelector('.totaux-facture')!.textContent).toContain(
        'Prise en charge (60 %)',
      );
      expect(element.querySelector('.total-reste-du')!.textContent!.replace(/\s/g, ' ')).toContain(
        '58,97 €',
      );
      expect(element.querySelectorAll('tbody tr')).toHaveLength(2);
      expect(element.textContent).toContain('Aucun paiement ni avoir');
    });

    it('garde la clé d’idempotence pour un nouvel essai et la renouvelle après un paiement', async () => {
      const { fixture, element } = await ouvrir(FACTURE);
      bouton(element, 'Enregistrer un paiement').click();
      await stabiliser(fixture);
      expect(element.querySelector<HTMLInputElement>('#paiement-montant')!.value).toBe('58,97');

      saisir(element, '#paiement-montant', '60');
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await stabiliser(fixture);
      expect(element.textContent).toContain('Le paiement ne dépasse pas le reste dû');
      http.expectNone('/api/v1/factures/f1/paiements');

      saisir(element, '#paiement-montant', '20,00');
      saisir(element, '#paiement-mode', 'CHEQUE');
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      const premier = http.expectOne({ method: 'POST', url: '/api/v1/factures/f1/paiements' });
      expect(premier.request.body).toEqual({ montant: 20, mode: 'CHEQUE' });
      const cle = premier.request.headers.get('Idempotency-Key');
      expect(cle).toMatch(/^[0-9a-f-]{36}$/);
      premier.error(new ProgressEvent('error'), { status: 0, statusText: 'Réseau' });
      await stabiliser(fixture);
      expect(element.querySelector('[role="alert"]')).not.toBeNull();

      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      const nouvelEssai = http.expectOne({ method: 'POST', url: '/api/v1/factures/f1/paiements' });
      expect(nouvelEssai.request.headers.get('Idempotency-Key')).toBe(cle);
      nouvelEssai.flush(PAYEE_EN_PARTIE);
      await stabiliser(fixture);
      expect(element.textContent).toContain('Paiement de 20,00');
      expect(element.textContent).toContain('Partiellement payée');
      expect(element.querySelector('#formulaire-paiement')).toBeNull();

      bouton(element, 'Enregistrer un paiement').click();
      await stabiliser(fixture);
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      const suivant = http.expectOne({ method: 'POST', url: '/api/v1/factures/f1/paiements' });
      expect(suivant.request.headers.get('Idempotency-Key')).not.toBe(cle);
      expect(suivant.request.body).toEqual({ montant: 38.97, mode: 'CARTE' });
      suivant.flush({ ...PAYEE_EN_PARTIE, resteDu: 0, etat: 'SOLDEE' });
      await stabiliser(fixture);
      expect(element.textContent).toContain('Soldée');
      expect(bouton(element, 'Enregistrer un paiement')).toBeUndefined();
    });

    it('émet un avoir avec un motif, plafonné au reste dû', async () => {
      const { fixture, element } = await ouvrir(PAYEE_EN_PARTIE);
      bouton(element, 'Émettre un avoir').click();
      await stabiliser(fixture);

      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await stabiliser(fixture);
      expect(element.textContent).toContain('Indiquez un motif');
      saisir(element, '#avoir-montant', '40');
      saisir(element, '#avoir-motif', 'Consultation facturée à tort');
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      await stabiliser(fixture);
      expect(element.textContent).toContain('L’avoir ne dépasse pas le reste dû');
      http.expectNone('/api/v1/factures/f1/avoirs');

      saisir(element, '#avoir-montant', '8,97');
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      const requete = http.expectOne({ method: 'POST', url: '/api/v1/factures/f1/avoirs' });
      expect(requete.request.body).toEqual({
        montant: 8.97,
        motif: 'Consultation facturée à tort',
      });
      requete.flush({
        ...PAYEE_EN_PARTIE,
        totalAvoirs: 8.97,
        resteDu: 30,
        avoirs: [
          {
            id: 'a1',
            numero: 'A-2026-000003',
            montant: 8.97,
            motif: 'Consultation facturée à tort',
            auteurNom: 'Secrétaire',
            emisLe: '2026-12-02T11:30:00Z',
          },
        ],
      });
      await stabiliser(fixture);
      expect(element.textContent).toContain('Avoir A-2026-000003');
      expect(element.textContent).toContain('Avoir de 8,97');
    });

    it('signale une facture introuvable', async () => {
      const fixture = TestBed.createComponent(FacturePage);
      fixture.componentRef.setInput('id', 'f1');
      fixture.detectChanges();
      http
        .expectOne('/api/v1/factures/f1')
        .flush(
          { code: 'FACTURATION_FACTURE_INTROUVABLE', detail: 'Cette facture n’existe pas.' },
          { status: 404, statusText: 'Not Found' },
        );
      await stabiliser(fixture);
      expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')).not.toBeNull();
    });
  });

  describe('sur la fiche patient et dans l’agenda', () => {
    it('liste les factures du patient', async () => {
      const fixture = TestBed.createComponent(FacturesPatient);
      fixture.componentRef.setInput('patientId', 'p1');
      fixture.detectChanges();
      await fixture.whenStable();
      http
        .expectOne('/api/v1/patients/p1/factures')
        .flush([{ ...RESUME, etat: 'SOLDEE', resteDu: 0 }]);
      await stabiliser(fixture);
      const element = fixture.nativeElement as HTMLElement;
      expect(element.textContent).toContain('F-2026-000042');
      expect(element.textContent).toContain('Soldée');
    });

    it('conclut à l’absence de facture après plusieurs recherches', async () => {
      const fixture = TestBed.createComponent(LienFactureRendezVous);
      fixture.componentRef.setInput('rendezVousId', 'r1');
      fixture.detectChanges();
      const element = fixture.nativeElement as HTMLElement;
      for (let tentative = 1; tentative <= TENTATIVES_RECHERCHE_FACTURE; tentative++) {
        await attendreRecherche();
        http
          .expectOne('/api/v1/rendez-vous/r1/facture')
          .flush(null, { status: 204, statusText: 'No Content' });
        await stabiliser(fixture);
        if (tentative < TENTATIVES_RECHERCHE_FACTURE) {
          expect(element.textContent).toContain('Recherche de la facture');
        }
      }
      expect(element.textContent).toContain('Pas de facture : aucun acte enregistré');
      await attendreRecherche();
      http.expectNone('/api/v1/rendez-vous/r1/facture');
    });

    it('affiche la facture émise peu après la fin du rendez-vous', async () => {
      const fixture = TestBed.createComponent(LienFactureRendezVous);
      fixture.componentRef.setInput('rendezVousId', 'r1');
      fixture.detectChanges();
      for (const reponse of [null, null]) {
        await attendreRecherche();
        http
          .expectOne('/api/v1/rendez-vous/r1/facture')
          .flush(reponse, { status: 204, statusText: 'No Content' });
        await stabiliser(fixture);
      }
      const element = fixture.nativeElement as HTMLElement;
      expect(element.textContent).not.toContain('Pas de facture');
      await attendreRecherche();
      http.expectOne('/api/v1/rendez-vous/r1/facture').flush(RESUME);
      await stabiliser(fixture);
      expect(element.textContent).toContain('Facture F-2026-000042');
    });

    it('relie le rendez-vous terminé à sa facture', async () => {
      const fixture = TestBed.createComponent(LienFactureRendezVous);
      fixture.componentRef.setInput('rendezVousId', 'r1');
      fixture.detectChanges();
      await fixture.whenStable();
      http.expectOne('/api/v1/rendez-vous/r1/facture').flush(RESUME);
      await stabiliser(fixture);
      const lien = (fixture.nativeElement as HTMLElement).querySelector('a')!;
      expect(lien.textContent).toContain('Facture F-2026-000042');
      expect(lien.getAttribute('href')).toBe('/facturation/f1');
    });
  });
});
