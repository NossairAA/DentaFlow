import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { Securite } from './securite';
import { SessionService, Utilisateur } from './session';

const DENTISTE: Utilisateur = {
  id: '0192-dentiste',
  identifiant: 'dentiste.demo',
  nomAffiche: 'Dr Claire Fictive',
  role: 'DENTISTE',
  motDePasseProvisoire: false,
  mfaActive: false,
};

const CODES = Array.from({ length: 10 }, (_, i) => `AAAA${i}-BBBB${i}`);

describe('Securite', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Securite],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  /** Laisse les promesses du composant se terminer, puis le rendu se faire. */
  async function attendre(fixture: { whenStable(): Promise<unknown> }) {
    await new Promise((fin) => setTimeout(fin));
    await fixture.whenStable();
  }

  async function ouvrir(etat: {
    active: boolean;
    obligatoire: boolean;
    codesSecoursRestants: number;
  }) {
    const fixture = TestBed.createComponent(Securite);
    fixture.detectChanges();
    http.expectOne('/api/v1/mfa').flush(etat);
    await attendre(fixture);
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  function bouton(element: HTMLElement, texte: string): HTMLButtonElement {
    return [...element.querySelectorAll('button')].find((b) => b.textContent?.includes(texte))!;
  }

  function saisir(element: HTMLElement, id: string, valeur: string) {
    const champ = element.querySelector<HTMLInputElement>(`#${id}`)!;
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
  }

  it('active la double authentification imposée, montre les codes puis ouvre l’application', async () => {
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const { fixture, element } = await ouvrir({
      active: false,
      obligatoire: true,
      codesSecoursRestants: 0,
    });
    expect(element.textContent).toContain('Votre rôle impose la double authentification');

    bouton(element, 'Activer la double authentification').click();
    http.expectOne('/api/v1/mfa/enrolement').flush({
      secret: 'ABCD EFGH',
      uri: 'otpauth://totp/x',
      qrCode: 'data:image/svg+xml;base64,PHN2Zy8+',
    });
    await attendre(fixture);
    expect(element.querySelector<HTMLImageElement>('img.qr-code')!.src).toContain(
      'data:image/svg+xml',
    );
    expect(element.querySelector('.secret-totp')?.textContent).toContain('ABCD EFGH');

    saisir(element, 'code-activation', '123456');
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    const activation = http.expectOne('/api/v1/mfa/activation');
    expect(activation.request.body).toEqual({ code: '123456' });
    activation.flush({
      session: {
        authentifie: true,
        etape: 'COMPLETE',
        utilisateur: { ...DENTISTE, mfaActive: true },
      },
      codesSecours: CODES,
    });
    await attendre(fixture);
    http
      .expectOne('/api/v1/mfa')
      .flush({ active: true, obligatoire: true, codesSecoursRestants: 10 });
    await attendre(fixture);

    expect(element.querySelectorAll('.codes-secours li')).toHaveLength(10);
    expect(TestBed.inject(SessionService).utilisateur()?.mfaActive).toBe(true);
    bouton(element, 'J’ai conservé mes codes').click();
    await attendre(fixture);
    expect(navigation).toHaveBeenCalledWith('/');
    expect(element.querySelector('.codes-secours')).toBeNull();
  });

  it('refuse un code mal formé sans appel au serveur', async () => {
    const { fixture, element } = await ouvrir({
      active: false,
      obligatoire: false,
      codesSecoursRestants: 0,
    });
    bouton(element, 'Activer la double authentification').click();
    http.expectOne('/api/v1/mfa/enrolement').flush({
      secret: 'ABCD',
      uri: 'otpauth://totp/x',
      qrCode: 'data:image/svg+xml;base64,PHN2Zy8+',
    });
    await attendre(fixture);

    saisir(element, 'code-activation', '12a');
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    await attendre(fixture);

    expect(element.querySelector('[role="alert"]')?.textContent).toContain('code à six chiffres');
  });

  it('ne propose pas la désactivation quand le rôle impose la double authentification', async () => {
    const { element } = await ouvrir({ active: true, obligatoire: true, codesSecoursRestants: 7 });

    expect(element.textContent).toContain('Codes de secours restants : 7');
    expect(bouton(element, 'Désactiver')).toBeUndefined();
    expect(bouton(element, 'Régénérer les codes de secours')).toBeDefined();
  });

  it('désactive la double authentification facultative avec un code', async () => {
    const { fixture, element } = await ouvrir({
      active: true,
      obligatoire: false,
      codesSecoursRestants: 10,
    });

    saisir(element, 'code-gestion', '654321');
    bouton(element, 'Désactiver').click();
    const desactivation = http.expectOne('/api/v1/mfa/desactivation');
    expect(desactivation.request.body).toEqual({ code: '654321' });
    desactivation.flush({
      authentifie: true,
      etape: 'COMPLETE',
      utilisateur: { ...DENTISTE, role: 'ASSISTANT', mfaActive: false },
    });
    await attendre(fixture);
    http
      .expectOne('/api/v1/mfa')
      .flush({ active: false, obligatoire: false, codesSecoursRestants: 0 });
    await attendre(fixture);

    expect(element.querySelector('[role="status"]')?.textContent).toContain('est désactivée');
  });

  it('régénère et affiche de nouveaux codes de secours', async () => {
    const { fixture, element } = await ouvrir({
      active: true,
      obligatoire: true,
      codesSecoursRestants: 2,
    });

    saisir(element, 'code-gestion', '111111');
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    http.expectOne('/api/v1/mfa/codes-de-secours').flush({ codesSecours: CODES });
    await attendre(fixture);
    http
      .expectOne('/api/v1/mfa')
      .flush({ active: true, obligatoire: true, codesSecoursRestants: 10 });
    await attendre(fixture);

    expect(element.querySelectorAll('.codes-secours li')).toHaveLength(10);
  });
});
