import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { Connexion } from './connexion';
import { Utilisateur } from './session';

const DENTISTE: Utilisateur = {
  id: '0192-dentiste',
  identifiant: 'dentiste.demo',
  nomAffiche: 'Dr Claire Fictive',
  role: 'DENTISTE',
  motDePasseProvisoire: false,
  mfaActive: true,
};

describe('Connexion', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Connexion],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function saisir(identifiant: string, motDePasse: string) {
    const fixture = TestBed.createComponent(Connexion);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const champ = (id: string) => element.querySelector<HTMLInputElement>(`#${id}`)!;
    champ('identifiant').value = identifiant;
    champ('identifiant').dispatchEvent(new Event('input'));
    champ('mot-de-passe').value = motDePasse;
    champ('mot-de-passe').dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    return { fixture, element };
  }

  it('demande les deux champs avant tout envoi', async () => {
    const { fixture, element } = await saisir('', '');
    await fixture.whenStable();

    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      'Saisissez votre identifiant et votre mot de passe.',
    );
  });

  it("affiche le message du serveur en cas d'échec et vide le mot de passe", async () => {
    const { fixture, element } = await saisir('dentiste.demo', 'mauvaise phrase');
    http.expectOne('/api/v1/session').flush(
      {
        code: 'IDENTITE_IDENTIFIANTS_INVALIDES',
        detail: 'Identifiant ou mot de passe incorrect, ou compte temporairement verrouillé.',
      },
      { status: 401, statusText: 'Unauthorized' },
    );
    await fixture.whenStable();

    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      'Identifiant ou mot de passe incorrect',
    );
    expect(element.querySelector<HTMLInputElement>('#mot-de-passe')!.value).toBe('');
  });

  it("mène à l'accueil après une connexion réussie", async () => {
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const { fixture } = await saisir('dentiste.demo', 'bonne phrase fictive');
    http
      .expectOne('/api/v1/session')
      .flush({ authentifie: true, etape: 'COMPLETE', utilisateur: DENTISTE });
    await fixture.whenStable();

    expect(navigation).toHaveBeenCalledWith('/');
  });

  it('mène au changement de mot de passe s’il est provisoire', async () => {
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const { fixture } = await saisir('dentiste.demo', 'phrase provisoire');
    http.expectOne('/api/v1/session').flush({
      authentifie: true,
      etape: 'MOT_DE_PASSE_A_CHANGER',
      utilisateur: { ...DENTISTE, motDePasseProvisoire: true },
    });
    await fixture.whenStable();

    expect(navigation).toHaveBeenCalledWith('/mot-de-passe');
  });

  it('mène à l’activation de la double authentification si le rôle l’impose', async () => {
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const { fixture } = await saisir('dentiste.demo', 'bonne phrase fictive');
    http
      .expectOne('/api/v1/session')
      .flush({ authentifie: true, etape: 'MFA_A_CONFIGURER', utilisateur: DENTISTE });
    await fixture.whenStable();

    expect(navigation).toHaveBeenCalledWith('/securite');
  });

  async function jusquAuCode() {
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const { fixture, element } = await saisir('dentiste.demo', 'bonne phrase fictive');
    http
      .expectOne('/api/v1/session')
      .flush({ authentifie: false, etape: 'MFA_A_VERIFIER', utilisateur: null });
    await fixture.whenStable();
    return { fixture, element, navigation };
  }

  function saisirCode(element: HTMLElement, code: string) {
    const champ = element.querySelector<HTMLInputElement>('#code')!;
    champ.value = code;
    champ.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
  }

  it('demande le code après le mot de passe, puis ouvre la session', async () => {
    const { fixture, element, navigation } = await jusquAuCode();

    expect(element.querySelector('h2')?.textContent).toContain('Vérification en deux étapes');
    expect(element.querySelector('#code')?.getAttribute('autocomplete')).toBe('one-time-code');
    expect(navigation).not.toHaveBeenCalled();
    saisirCode(element, '123456');
    const verification = http.expectOne('/api/v1/session/verification-mfa');
    expect(verification.request.body).toEqual({ code: '123456' });
    verification.flush({ authentifie: true, etape: 'COMPLETE', utilisateur: DENTISTE });
    await fixture.whenStable();

    expect(navigation).toHaveBeenCalledWith('/');
  });

  it('accepte un code de secours à la place du code de l’application', async () => {
    const { fixture, element } = await jusquAuCode();
    element.querySelector<HTMLButtonElement>('.bouton-lien')!.click();
    await fixture.whenStable();

    expect(element.querySelector('label[for="code"]')?.textContent).toContain('Code de secours');
    saisirCode(element, '7K3QD-M9XAP');
    http
      .expectOne('/api/v1/session/verification-mfa')
      .flush({ authentifie: true, etape: 'COMPLETE', utilisateur: DENTISTE });
    await fixture.whenStable();
  });

  it('garde l’étape du code après un code faux', async () => {
    const { fixture, element } = await jusquAuCode();
    saisirCode(element, '000000');
    http.expectOne('/api/v1/session/verification-mfa').flush(
      {
        code: 'IDENTITE_CODE_MFA_INVALIDE',
        detail: 'Code de vérification incorrect ou déjà utilisé.',
      },
      { status: 401, statusText: 'Unauthorized' },
    );
    await fixture.whenStable();

    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      'Code de vérification incorrect',
    );
    expect(element.querySelector('#code')).not.toBeNull();
  });

  it('revient au mot de passe quand le compte est verrouillé', async () => {
    const { fixture, element } = await jusquAuCode();
    saisirCode(element, '000000');
    http.expectOne('/api/v1/session/verification-mfa').flush(
      {
        code: 'IDENTITE_IDENTIFIANTS_INVALIDES',
        detail: 'Identifiant ou mot de passe incorrect, ou compte temporairement verrouillé.',
      },
      { status: 401, statusText: 'Unauthorized' },
    );
    await fixture.whenStable();

    expect(element.querySelector('#mot-de-passe')).not.toBeNull();
    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      'temporairement verrouillé',
    );
  });
});
