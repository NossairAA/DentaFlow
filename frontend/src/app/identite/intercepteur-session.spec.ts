import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { intercepteurSession } from './intercepteur-session';
import { SessionService } from './session';

describe('intercepteurSession', () => {
  let http: HttpTestingController;
  let client: HttpClient;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([intercepteurSession])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    client = TestBed.inject(HttpClient);
  });

  afterEach(() => http.verify());

  it('renvoie vers la connexion quand le serveur a fermé la session', async () => {
    const oubli = vi.spyOn(TestBed.inject(SessionService), 'oublier');
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    const appel = firstValueFrom(client.get('/api/v1/comptes'));
    http.expectOne('/api/v1/comptes').flush(null, { status: 401, statusText: 'Unauthorized' });

    await expect(appel).rejects.toBeDefined();
    expect(oubli).toHaveBeenCalled();
    expect(navigation).toHaveBeenCalledWith(['/connexion'], { queryParams: { expiree: 1 } });
  });

  it('laisse la page de connexion traiter ses propres refus', async () => {
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigate');

    const appel = firstValueFrom(client.post('/api/v1/session', {}));
    http.expectOne('/api/v1/session').flush(null, { status: 401, statusText: 'Unauthorized' });

    await expect(appel).rejects.toBeDefined();
    expect(navigation).not.toHaveBeenCalled();
  });
});
