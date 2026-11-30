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
    http.expectOne('/api/v1/session').flush({ authentifie: true, utilisateur: DENTISTE });
    await fixture.whenStable();

    expect(navigation).toHaveBeenCalledWith('/');
  });

  it('mène au changement de mot de passe s’il est provisoire', async () => {
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const { fixture } = await saisir('dentiste.demo', 'phrase provisoire');
    http
      .expectOne('/api/v1/session')
      .flush({ authentifie: true, utilisateur: { ...DENTISTE, motDePasseProvisoire: true } });
    await fixture.whenStable();

    expect(navigation).toHaveBeenCalledWith('/mot-de-passe');
  });
});
