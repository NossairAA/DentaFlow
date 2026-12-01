import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Journal, bilanVerification, dateHeure, libelleAction, libelleMotif } from './journal';
import { EntreeAudit, VerificationChaine } from './journal.service';

const CONNEXION: EntreeAudit = {
  numero: 12,
  horodatage: '2026-12-01T08:30:00Z',
  utilisateurId: '0192-dentiste',
  nomAffiche: 'Dr Claire Fictive',
  role: 'DENTISTE',
  action: 'CONNEXION_REUSSIE',
  typeRessource: 'COMPTE',
  ressourceId: '01920000-0000-7000-8000-0000a1b2c3d4',
  patientId: null,
  resultat: 'SUCCES',
  motif: null,
  adresseIp: '10.0.0.1',
  empreinte: 'a'.repeat(64),
};

const ECHEC: EntreeAudit = {
  ...CONNEXION,
  numero: 13,
  utilisateurId: null,
  nomAffiche: null,
  role: null,
  action: 'CONNEXION_ECHOUEE',
  typeRessource: null,
  ressourceId: null,
  resultat: 'ECHEC',
  motif: 'COMPTE_INCONNU',
};

const URL_PAGE = '/api/v1/audit/entrees?page=0&taille=50';

describe('Journal', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Journal],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function afficher(elements: EntreeAudit[]) {
    const fixture = TestBed.createComponent(Journal);
    http.expectOne(URL_PAGE).flush({ elements, page: 0, taille: 50, total: elements.length });
    await fixture.whenStable();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  it('liste les entrées avec leur auteur et leur résultat', async () => {
    const { element } = await afficher([ECHEC, CONNEXION]);
    const lignes = element.querySelectorAll('tbody tr');

    expect(lignes).toHaveLength(2);
    expect(lignes[0].textContent).toContain('Anonyme');
    expect(lignes[0].textContent).toContain('Échec de connexion');
    expect(lignes[0].textContent).toContain('compte inconnu');
    expect(lignes[1].textContent).toContain('Dr Claire Fictive');
    expect(lignes[1].textContent).toContain('Dentiste');
    expect(lignes[1].textContent).toContain('a1b2c3d4');
  });

  it('signale un journal vide', async () => {
    const { element } = await afficher([]);

    expect(element.querySelector('table')).toBeNull();
    expect(element.textContent).toContain('aucune entrée');
  });

  it('vérifie l’intégrité et affiche le bilan', async () => {
    const { fixture, element } = await afficher([CONNEXION]);
    const bouton = Array.from(element.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Vérifier'),
    )!;

    bouton.click();
    http.expectOne('/api/v1/audit/verification').flush({
      integre: false,
      entreesVerifiees: 11,
      numeroEnDefaut: 12,
      anomalie: 'CONTENU_ALTERE',
      verifieeLe: '2026-12-01T09:00:00Z',
    } satisfies VerificationChaine);
    await fixture.whenStable();

    const bilan = element.querySelector('[role="status"]');
    expect(bilan?.className).toContain('message-erreur');
    expect(bilan?.textContent).toContain('altéré à l’entrée n° 12');
  });

  it('affiche une erreur si le journal ne se charge pas', async () => {
    const fixture = TestBed.createComponent(Journal);
    http.expectOne(URL_PAGE).flush(null, { status: 503, statusText: 'Indisponible' });
    await fixture.whenStable();

    expect(
      (fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent,
    ).toContain('Le journal n’a pas pu être chargé.');
  });
});

describe('Libellés du journal', () => {
  it('affiche la date et l’heure de Paris', () => {
    expect(dateHeure('2026-12-01T08:30:05Z')).toBe('01/12/2026 09:30:05');
    expect(dateHeure('2026-07-01T08:30:05Z')).toBe('01/07/2026 10:30:05');
  });

  it('garde le code d’une action ou d’un motif inconnus', () => {
    expect(libelleAction({ action: 'DOSSIER_CONSULTE' })).toBe('DOSSIER_CONSULTE');
    expect(libelleAction({ action: 'ROLE_CHANGE' })).toBe('Changement de rôle');
    expect(libelleMotif('AUTRE_MOTIF')).toBe('AUTRE_MOTIF');
  });

  it('résume une chaîne intègre', () => {
    expect(
      bilanVerification({
        integre: true,
        entreesVerifiees: 42,
        numeroEnDefaut: null,
        anomalie: null,
        verifieeLe: '2026-12-01T08:30:05Z',
      }),
    ).toBe('Journal intègre : 42 entrées vérifiées le 01/12/2026 09:30:05.');
  });
});
