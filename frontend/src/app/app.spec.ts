import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App, initialesDe } from './app';

describe('App', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function texte(fixture: { nativeElement: unknown }): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  it('rappelle que les données sont fictives', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();

    expect(texte(fixture)).toContain('toutes les données de cette application sont fictives');
    http.expectOne('/api/v1/application');
  });

  it("affiche la version renvoyée par l'API", async () => {
    const fixture = TestBed.createComponent(App);
    http
      .expectOne('/api/v1/application')
      .flush({ nom: 'DentaFlow', version: '0.1.0', donneesFictives: true });
    await fixture.whenStable();

    expect(texte(fixture)).toContain('API disponible, version 0.1.0');
  });

  it('signale une API indisponible', async () => {
    const fixture = TestBed.createComponent(App);
    http
      .expectOne('/api/v1/application')
      .flush(null, { status: 503, statusText: 'Service Unavailable' });
    await fixture.whenStable();

    expect(texte(fixture)).toContain('API indisponible');
  });

  it("calcule les initiales de l'avatar sans les titres", () => {
    expect(initialesDe('Dr Claire Fictive')).toBe('CF');
    expect(initialesDe('Jean Paul Exemple')).toBe('JE');
    expect(initialesDe('admin')).toBe('A');
    expect(initialesDe('  ')).toBe('');
  });
});
