import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  Router,
  RouterStateSnapshot,
  UrlTree,
  provideRouter,
} from '@angular/router';
import { exigeAnonyme, exigeRole, exigeSession, retourSur } from './gardes';
import { SessionService, Utilisateur } from './session';

const DENTISTE: Utilisateur = {
  id: '0192-dentiste',
  identifiant: 'dentiste.demo',
  nomAffiche: 'Dr Claire Fictive',
  role: 'DENTISTE',
  motDePasseProvisoire: false,
};

describe('Gardes de session', () => {
  let session: SessionService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    session = TestBed.inject(SessionService);
    http = TestBed.inject(HttpTestingController);
  });

  async function connecter(utilisateur: Utilisateur): Promise<void> {
    const chargement = session.charger();
    http.expectOne('/api/v1/session').flush({ authentifie: true, utilisateur });
    await chargement;
  }

  function verifier(garde: typeof exigeSession, url: string): unknown {
    return TestBed.runInInjectionContext(() =>
      garde({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot),
    );
  }

  function versChemin(resultat: unknown): string {
    expect(resultat).toBeInstanceOf(UrlTree);
    return TestBed.inject(Router).serializeUrl(resultat as UrlTree);
  }

  it('renvoie un visiteur anonyme vers la connexion en gardant la page demandée', () => {
    expect(versChemin(verifier(exigeSession, '/administration/comptes'))).toBe(
      '/connexion?retour=%2Fadministration%2Fcomptes',
    );
  });

  it('laisse passer un utilisateur connecté', async () => {
    await connecter(DENTISTE);
    expect(verifier(exigeSession, '/')).toBe(true);
  });

  it('impose le changement d’un mot de passe provisoire', async () => {
    await connecter({ ...DENTISTE, motDePasseProvisoire: true });
    expect(versChemin(verifier(exigeSession, '/'))).toBe('/mot-de-passe');
    expect(verifier(exigeSession, '/mot-de-passe')).toBe(true);
  });

  it('réserve une page à un rôle', async () => {
    await connecter(DENTISTE);
    expect(versChemin(verifier(exigeRole('ADMIN'), '/administration/comptes'))).toBe('/');
    expect(verifier(exigeRole('DENTISTE'), '/')).toBe(true);
  });

  it('écarte un utilisateur connecté de la page de connexion', async () => {
    expect(verifier(exigeAnonyme, '/connexion')).toBe(true);
    await connecter(DENTISTE);
    expect(versChemin(verifier(exigeAnonyme, '/connexion'))).toBe('/');
  });
});

describe('retourSur', () => {
  it("n'accepte qu'un chemin interne", () => {
    expect(retourSur('/administration/comptes')).toBe('/administration/comptes');
    expect(retourSur('//site-malveillant.example')).toBe('/');
    expect(retourSur('https://site-malveillant.example')).toBe('/');
    expect(retourSur(null)).toBe('/');
  });
});
