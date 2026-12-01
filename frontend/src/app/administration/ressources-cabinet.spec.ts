import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Praticien } from '../agenda/agenda.service';
import { RessourcesCabinet } from './ressources-cabinet';

async function stabiliser(fixture: ComponentFixture<unknown>): Promise<void> {
  await fixture.whenStable();
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
}

const PRATICIEN: Praticien = {
  id: 'p1',
  utilisateurId: 'u1',
  nom: 'Dr Claire Fictive',
  specialite: 'OMNIPRATIQUE',
  actif: true,
  version: 3,
};

describe('Praticiens et fauteuils', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [RessourcesCabinet],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function repondre(comptes: { id: string; nomAffiche: string }[]): void {
    http.expectOne('/api/v1/agenda/praticiens').flush([PRATICIEN]);
    http
      .expectOne('/api/v1/agenda/fauteuils')
      .flush([{ id: 'f1', libelle: 'Fauteuil 1', actif: true, version: 0 }]);
    http.expectOne('/api/v1/agenda/praticiens/comptes-disponibles').flush(comptes);
  }

  async function ouvrir(comptes: { id: string; nomAffiche: string }[]) {
    const fixture = TestBed.createComponent(RessourcesCabinet);
    fixture.detectChanges();
    repondre(comptes);
    await stabiliser(fixture);
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  it('liste les ressources et rattache un praticien au compte choisi', async () => {
    const { fixture, element } = await ouvrir([{ id: 'u9', nomAffiche: 'Dr Nouveau Fictif' }]);
    expect(element.querySelector('tbody')?.textContent).toContain('Dr Claire Fictive');
    expect(element.textContent).toContain('Fauteuil 1');

    element
      .querySelector<HTMLFormElement>('form[aria-label="Ajouter un praticien"]')!
      .dispatchEvent(new Event('submit'));
    const requete = http.expectOne('/api/v1/agenda/praticiens');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({ utilisateurId: 'u9', specialite: 'OMNIPRATIQUE' });
    requete.flush({ ...PRATICIEN, id: 'p9' });
    await fixture.whenStable();
    repondre([]);
    await stabiliser(fixture);
    expect(element.querySelector('.message-succes')?.textContent).toContain('Praticien ajouté');
    expect(element.textContent).toContain('Tous les comptes dentistes actifs sont déjà rattachés');
  });

  it('envoie la version lue pour désactiver et affiche le refus du serveur', async () => {
    const { fixture, element } = await ouvrir([]);
    Array.from(element.querySelectorAll('button'))
      .find((bouton) => bouton.textContent?.includes('Désactiver Dr Claire Fictive'))!
      .click();
    const requete = http.expectOne('/api/v1/agenda/praticiens/p1');
    expect(requete.request.body).toEqual({ specialite: 'OMNIPRATIQUE', actif: false, version: 3 });
    requete.flush(
      {
        code: 'AGENDA_RENDEZ_VOUS_A_VENIR',
        detail: 'Déplacez ou annulez d’abord les rendez-vous à venir.',
      },
      { status: 409, statusText: 'Conflict' },
    );
    await fixture.whenStable();
    repondre([]);
    await stabiliser(fixture);
    expect(element.querySelector('[role="alert"]')?.textContent).toContain('rendez-vous à venir');
  });

  it('signale un libellé de fauteuil manquant sans appeler le serveur', async () => {
    const { fixture, element } = await ouvrir([]);
    element
      .querySelector<HTMLFormElement>('#formulaire-fauteuil')!
      .dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    expect(element.querySelector('#fauteuil-libelle-erreur')?.textContent).toContain('libellé');
  });

  it('ajoute un fauteuil avec le libellé saisi', async () => {
    const { fixture, element } = await ouvrir([]);
    const champ = element.querySelector<HTMLInputElement>('#fauteuil-libelle')!;
    champ.value = 'Fauteuil 4';
    champ.dispatchEvent(new Event('input'));
    Array.from(element.querySelectorAll('button'))
      .find((bouton) => bouton.textContent?.includes('Ajouter le fauteuil'))!
      .click();
    const requete = http.expectOne(
      (r) => r.method === 'POST' && r.url === '/api/v1/agenda/fauteuils',
    );
    expect(requete.request.body).toEqual({ libelle: 'Fauteuil 4' });
    requete.flush({ id: 'f4', libelle: 'Fauteuil 4', actif: true, version: 0 });
    await fixture.whenStable();
    repondre([]);
    await stabiliser(fixture);
    expect(element.querySelector('.message-succes')?.textContent).toContain('Fauteuil ajouté');
    expect(element.querySelector('#fauteuil-libelle-erreur')).toBeNull();
  });
});
