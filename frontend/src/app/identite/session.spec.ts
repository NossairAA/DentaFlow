import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { SessionService, Utilisateur, messageErreur } from './session';

const DENTISTE: Utilisateur = {
  id: '0192-dentiste',
  identifiant: 'dentiste.demo',
  nomAffiche: 'Dr Claire Fictive',
  role: 'DENTISTE',
  motDePasseProvisoire: false,
};

describe('SessionService', () => {
  let session: SessionService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    session = TestBed.inject(SessionService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it("charge l'utilisateur d'une session ouverte", async () => {
    const chargement = session.charger();
    http.expectOne('/api/v1/session').flush({ authentifie: true, utilisateur: DENTISTE });
    await chargement;

    expect(session.utilisateur()).toEqual(DENTISTE);
    expect(session.connecte()).toBe(true);
  });

  it('reste anonyme si la session ne peut pas être lue', async () => {
    const chargement = session.charger();
    http.expectOne('/api/v1/session').flush(null, { status: 503, statusText: 'Indisponible' });
    await chargement;

    expect(session.connecte()).toBe(false);
  });

  it('se connecte avec un identifiant et un mot de passe', async () => {
    const connexion = session.connecter('dentiste.demo', 'phrase fictive');
    const requete = http.expectOne('/api/v1/session');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({
      identifiant: 'dentiste.demo',
      motDePasse: 'phrase fictive',
    });
    requete.flush({ authentifie: true, utilisateur: DENTISTE });

    await expect(connexion).resolves.toEqual(DENTISTE);
    expect(session.utilisateur()).toEqual(DENTISTE);
  });

  it('change le mot de passe et met à jour l’utilisateur', async () => {
    const changement = session.changerMotDePasse('ancienne phrase', 'nouvelle phrase');
    const requete = http.expectOne('/api/v1/session/mot-de-passe');
    expect(requete.request.method).toBe('PUT');
    requete.flush({ authentifie: true, utilisateur: DENTISTE });
    await changement;

    expect(session.utilisateur()).toEqual(DENTISTE);
  });

  it('se déconnecte puis récupère un nouveau jeton CSRF', async () => {
    const deconnexion = session.deconnecter();
    const suppression = http.expectOne('/api/v1/session');
    expect(suppression.request.method).toBe('DELETE');
    suppression.flush(null, { status: 204, statusText: 'No Content' });
    await Promise.resolve();
    await Promise.resolve();
    http.expectOne('/api/v1/session').flush({ authentifie: false, utilisateur: null });
    await deconnexion;

    expect(session.connecte()).toBe(false);
  });
});

describe('messageErreur', () => {
  it('reprend le détail d’un ProblemDetail', () => {
    const erreur = new HttpErrorResponse({
      status: 401,
      error: { code: 'IDENTITE_IDENTIFIANTS_INVALIDES', detail: 'Identifiant incorrect.' },
    });
    expect(messageErreur(erreur, 'défaut')).toBe('Identifiant incorrect.');
  });

  it('masque les erreurs serveur et réseau', () => {
    expect(
      messageErreur(new HttpErrorResponse({ status: 500, error: { detail: 'x' } }), 'défaut'),
    ).toBe('défaut');
    expect(messageErreur(new HttpErrorResponse({ status: 0 }), 'défaut')).toBe('défaut');
    expect(messageErreur(new Error('x'), 'défaut')).toBe('défaut');
  });
});
