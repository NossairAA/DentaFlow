import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { SessionService, Utilisateur } from '../identite/session';
import { FichePatientPage } from './fiche-patient';
import { ListePatients } from './liste-patients';
import { DossierMedical, FichePatient, dateLisible, facultatif } from './patients.service';

const ID = '0192-patient';

const FICHE: FichePatient = {
  id: ID,
  nom: 'Exemple',
  prenom: 'Élodie',
  dateNaissance: '1988-03-14',
  telephone: '01 99 00 10 01',
  courriel: null,
  adresse: null,
  statut: 'ACTIF',
  archiveLe: null,
  version: 2,
};

const DOSSIER: DossierMedical = {
  antecedents: [],
  allergies: [
    {
      id: '0192-allergie',
      substance: 'Pénicilline',
      severite: 'SEVERE',
      saisiPar: 'Dr Claire Fictive',
      saisiLe: '2026-12-01T09:00:00Z',
      retrait: null,
    },
  ],
  consentements: [],
};

function utilisateur(role: Utilisateur['role']): Utilisateur {
  return {
    id: '0192-moi',
    identifiant: 'moi.demo',
    nomAffiche: 'Compte fictif',
    role,
    motDePasseProvisoire: false,
    mfaActive: true,
  };
}

/** Laisse les requêtes résolues se propager, puis met l'affichage à jour. */
async function stabiliser(fixture: ComponentFixture<unknown>): Promise<void> {
  await fixture.whenStable();
  fixture.detectChanges();
  await fixture.whenStable();
}

describe('Patients', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ListePatients, FichePatientPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function connecter(role: Utilisateur['role']): Promise<void> {
    const session = TestBed.inject(SessionService);
    const chargement = session.charger();
    http
      .expectOne('/api/v1/session')
      .flush({ authentifie: true, etape: 'COMPLETE', utilisateur: utilisateur(role) });
    await chargement;
  }

  async function ouvrirFiche(role: Utilisateur['role']) {
    await connecter(role);
    const fixture = TestBed.createComponent(FichePatientPage);
    fixture.componentRef.setInput('id', ID);
    fixture.detectChanges();
    http.expectOne(`/api/v1/patients/${ID}`).flush(FICHE);
    await stabiliser(fixture);
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  it('liste les patients puis recherche sans appeler le serveur pour une seule lettre', async () => {
    const fixture = TestBed.createComponent(ListePatients);
    http
      .expectOne('/api/v1/patients?page=0&taille=20&inclureArchives=false')
      .flush({ elements: [FICHE], page: 0, taille: 20, total: 1 });
    await stabiliser(fixture);
    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('tbody')?.textContent).toContain('Exemple');

    const champ = element.querySelector<HTMLInputElement>('#recherche-patient')!;
    champ.value = 'é';
    champ.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    await stabiliser(fixture);
    expect(element.querySelector('[role="alert"]')?.textContent).toContain('au moins 2 lettres');

    champ.value = 'élo';
    champ.dispatchEvent(new Event('input'));
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    http
      .expectOne('/api/v1/patients?page=0&taille=20&inclureArchives=false&recherche=%C3%A9lo')
      .flush({ elements: [], page: 0, taille: 20, total: 0 });
    await stabiliser(fixture);
    expect(element.querySelector('[role="status"]')?.textContent).toContain('Aucun dossier');
  });

  it('ne charge pas le dossier médical pour la secrétaire', async () => {
    const { element } = await ouvrirFiche('SECRETAIRE');

    http.expectNone(`/api/v1/patients/${ID}/dossier-medical`);
    expect(element.textContent).toContain('Élodie Exemple');
    expect(element.textContent).not.toContain('Allergies');
    expect(element.textContent).toContain('Archiver le dossier');
  });

  it('montre le dossier médical à l’assistant sans action médicale', async () => {
    const { fixture, element } = await ouvrirFiche('ASSISTANT');
    http.expectOne(`/api/v1/patients/${ID}/dossier-medical`).flush(DOSSIER);
    await stabiliser(fixture);

    expect(element.textContent).toContain('Pénicilline');
    expect(element.textContent).not.toContain('Ajouter l’allergie');
    expect(element.textContent).not.toContain('Archiver le dossier');
  });

  it('permet au dentiste de retirer une allergie avec un motif', async () => {
    const { fixture, element } = await ouvrirFiche('DENTISTE');
    http.expectOne(`/api/v1/patients/${ID}/dossier-medical`).flush(DOSSIER);
    await stabiliser(fixture);

    Array.from(element.querySelectorAll('button'))
      .find((bouton) => bouton.textContent?.includes('Retirer'))!
      .click();
    await stabiliser(fixture);
    const motif = element.querySelector<HTMLInputElement>('#motif-retrait')!;
    motif.value = 'Erreur de saisie';
    motif.dispatchEvent(new Event('input'));
    motif.closest('form')!.dispatchEvent(new Event('submit'));

    const requete = http.expectOne(`/api/v1/patients/${ID}/allergies/0192-allergie/retrait`);
    expect(requete.request.body).toEqual({ motif: 'Erreur de saisie' });
    requete.flush({});
    await stabiliser(fixture);
    http.expectOne(`/api/v1/patients/${ID}/dossier-medical`).flush(DOSSIER);
    await stabiliser(fixture);
    expect(element.querySelector('[role="status"]')?.textContent).toContain('retiré du dossier');
  });

  it('envoie la version lue avec la modification de l’identité', async () => {
    const { fixture, element } = await ouvrirFiche('SECRETAIRE');

    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    const requete = http.expectOne(`/api/v1/patients/${ID}`);
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body.version).toBe(2);
    expect(requete.request.body.courriel).toBeNull();
    requete.flush({ ...FICHE, version: 3 });
    await stabiliser(fixture);

    expect(element.querySelector('[role="status"]')?.textContent).toContain('enregistrées');
  });

  it('affiche un dossier archivé en lecture seule', async () => {
    await connecter('SECRETAIRE');
    const fixture = TestBed.createComponent(FichePatientPage);
    fixture.componentRef.setInput('id', ID);
    fixture.detectChanges();
    http
      .expectOne(`/api/v1/patients/${ID}`)
      .flush({ ...FICHE, statut: 'ARCHIVE', archiveLe: '2026-12-01T10:00:00Z' });
    await stabiliser(fixture);
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('lecture seule');
    expect(element.querySelector<HTMLInputElement>('#fiche-nom')!.disabled).toBe(true);
    expect(element.textContent).not.toContain('Enregistrer');
  });
});

describe('Outils du dossier patient', () => {
  it('formate une date civile sans décalage de fuseau', () => {
    expect(dateLisible('1988-03-14')).toBe('14 mars 1988');
    expect(dateLisible(null)).toBe('');
  });

  it('transforme une saisie vide en null', () => {
    expect(facultatif('  ')).toBeNull();
    expect(facultatif(' 01 99 ')).toBe('01 99');
  });
});
