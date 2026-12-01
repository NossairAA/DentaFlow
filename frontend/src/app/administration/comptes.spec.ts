import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Comptes } from './comptes';
import { Compte } from './comptes.service';

const ASSISTANT: Compte = {
  id: '0192-assistant',
  identifiant: 'assistant.demo',
  nomAffiche: 'Hugo Fictif',
  role: 'ASSISTANT',
  actif: true,
  verrouille: true,
  motDePasseProvisoire: false,
  mfaActive: false,
  creeLe: '2026-11-30T08:00:00Z',
};

describe('Comptes', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Comptes],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function page(elements: Compte[]) {
    return { elements, page: 0, taille: 20, total: elements.length };
  }

  async function afficher() {
    const fixture = TestBed.createComponent(Comptes);
    http.expectOne('/api/v1/comptes?page=0&taille=20').flush(page([ASSISTANT]));
    await fixture.whenStable();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  it('liste les comptes avec leur état', async () => {
    const { element } = await afficher();

    expect(element.querySelector('tbody')?.textContent).toContain('assistant.demo');
    expect(element.querySelector('tbody')?.textContent).toContain('Verrouillé');
  });

  it('déverrouille un compte puis recharge la liste', async () => {
    const { fixture, element } = await afficher();
    const bouton = Array.from(element.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Déverrouiller'),
    )!;

    bouton.click();
    const requete = http.expectOne(`/api/v1/comptes/${ASSISTANT.id}/deverrouillage`);
    expect(requete.request.method).toBe('POST');
    requete.flush({ ...ASSISTANT, verrouille: false });
    await fixture.whenStable();
    http
      .expectOne('/api/v1/comptes?page=0&taille=20')
      .flush(page([{ ...ASSISTANT, verrouille: false }]));
    await fixture.whenStable();

    expect(element.querySelector('[role="status"]')?.textContent).toContain(
      'Compte assistant.demo déverrouillé.',
    );
  });

  it('refuse un formulaire de création incomplet sans appeler le serveur', async () => {
    const { fixture, element } = await afficher();
    const formulaire = element.querySelectorAll('form');

    formulaire[formulaire.length - 1].dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      'Vérifiez le formulaire',
    );
  });
});
