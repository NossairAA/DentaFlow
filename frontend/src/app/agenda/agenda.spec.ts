import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { SessionService, Utilisateur } from '../identite/session';
import { Agenda } from './agenda';
import {
  Fauteuil,
  Praticien,
  RendezVous,
  decalerJour,
  dureeLisible,
  heure,
  jourDe,
  jourDuCabinet,
  jourLisible,
  libereLeCreneau,
} from './agenda.service';

const JOUR = '2027-03-02';

const PRATICIENS: Praticien[] = [
  {
    id: 'p1',
    utilisateurId: 'u1',
    nom: 'Dr Claire Fictive',
    specialite: 'OMNIPRATIQUE',
    actif: true,
    version: 0,
  },
  {
    id: 'p2',
    utilisateurId: 'u2',
    nom: 'Dr Paul Fictif',
    specialite: 'ORTHODONTIE',
    actif: false,
    version: 0,
  },
];

const FAUTEUILS: Fauteuil[] = [{ id: 'f1', libelle: 'Fauteuil 1', actif: true, version: 0 }];

function rendezVous(statut: RendezVous['statut'], id = 'r1'): RendezVous {
  return {
    id,
    patient: { id: 'pat1', nom: 'Exemple', prenom: 'Élodie' },
    praticienId: 'p1',
    fauteuilId: 'f1',
    debut: '2027-03-02T09:00:00Z',
    fin: '2027-03-02T09:30:00Z',
    debutLocal: '2027-03-02T10:00:00',
    finLocal: '2027-03-02T10:30:00',
    dureeMinutes: 30,
    motif: 'CONTROLE',
    statut,
    causeAnnulation: null,
    annuleParNom: null,
    version: 4,
  };
}

function utilisateur(role: Utilisateur['role']): Utilisateur {
  return {
    id: 'moi',
    identifiant: 'moi.demo',
    nomAffiche: 'Compte fictif',
    role,
    motDePasseProvisoire: false,
    mfaActive: true,
  };
}

async function stabiliser(fixture: ComponentFixture<unknown>): Promise<void> {
  await fixture.whenStable();
  fixture.detectChanges();
  await fixture.whenStable();
  fixture.detectChanges();
}

describe('Agenda', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Agenda],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function ouvrir(role: Utilisateur['role'], journee: RendezVous[]) {
    const session = TestBed.inject(SessionService);
    const chargement = session.charger();
    http
      .expectOne('/api/v1/session')
      .flush({ authentifie: true, etape: 'COMPLETE', utilisateur: utilisateur(role) });
    await chargement;
    const fixture = TestBed.createComponent(Agenda);
    fixture.componentRef.setInput('jour', JOUR);
    fixture.detectChanges();
    http
      .expectOne(`/api/v1/agenda/rendez-vous?jour=${JOUR}`)
      .flush({ jour: JOUR, rendezVous: journee });
    http.expectOne('/api/v1/agenda/praticiens').flush(PRATICIENS);
    http.expectOne('/api/v1/agenda/fauteuils').flush(FAUTEUILS);
    await stabiliser(fixture);
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  function bouton(element: HTMLElement, texte: string): HTMLButtonElement | undefined {
    return Array.from(element.querySelectorAll('button')).find((candidat) =>
      candidat.textContent?.includes(texte),
    );
  }

  it('affiche une colonne par praticien actif avec ses rendez-vous', async () => {
    const { element } = await ouvrir('SECRETAIRE', [rendezVous('PLANIFIE')]);
    expect(element.querySelector('h2#titre-journee')?.textContent).toContain('mardi 2 mars 2027');
    const colonnes = element.querySelectorAll('.colonne-agenda');
    expect(colonnes).toHaveLength(1);
    expect(colonnes[0]?.textContent).toContain('Dr Claire Fictive');
    expect(colonnes[0]?.textContent).toContain('10:00 à 10:30');
    expect(colonnes[0]?.textContent).toContain('Exemple');
    expect(colonnes[0]?.textContent).toContain('Contrôle, 30 min, Fauteuil 1');
    expect(element.querySelector('[role="status"]')?.textContent).toContain('1 rendez-vous');
  });

  it('propose les actions selon le statut et le rôle', async () => {
    const secretaire = await ouvrir('SECRETAIRE', [rendezVous('ARRIVE')]);
    expect(bouton(secretaire.element, 'Commencer')).toBeUndefined();
    secretaire.fixture.destroy();
    TestBed.resetTestingModule();
  });

  it('montre « Commencer » à l’assistant et « Terminer » au dentiste seulement', async () => {
    const assistant = await ouvrir('ASSISTANT', [
      rendezVous('ARRIVE'),
      rendezVous('EN_COURS', 'r2'),
    ]);
    expect(bouton(assistant.element, 'Commencer')).toBeDefined();
    expect(bouton(assistant.element, 'Terminer')).toBeUndefined();
  });

  it('envoie la version lue avec une transition puis recharge la journée', async () => {
    const { fixture, element } = await ouvrir('DENTISTE', [rendezVous('EN_COURS')]);
    bouton(element, 'Terminer')!.click();
    const requete = http.expectOne('/api/v1/agenda/rendez-vous/r1/fin');
    expect(requete.request.body).toEqual({ version: 4 });
    requete.flush(rendezVous('TERMINE'));
    await fixture.whenStable();
    http.expectOne(`/api/v1/agenda/rendez-vous?jour=${JOUR}`).flush({
      jour: JOUR,
      rendezVous: [rendezVous('TERMINE')],
    });
    await stabiliser(fixture);
    expect(element.querySelector('.message-succes')?.textContent).toContain('Rendez-vous terminé');
    expect(element.querySelector('.rendez-vous-termine')).not.toBeNull();
  });

  it('demande la cause avant d’annuler et affiche le refus du serveur', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE', [rendezVous('PLANIFIE')]);
    bouton(element, 'Annuler')!.click();
    await stabiliser(fixture);
    const cabinet = element.querySelectorAll<HTMLInputElement>('input[type="radio"]')[1]!;
    cabinet.click();
    bouton(element, 'Confirmer l’annulation')!.click();
    const requete = http.expectOne('/api/v1/agenda/rendez-vous/r1/annulation');
    expect(requete.request.body).toEqual({ cause: 'CABINET', version: 4 });
    requete.flush(
      { code: 'MODIFICATION_CONCURRENTE', detail: 'La donnée a été modifiée entre-temps.' },
      { status: 409, statusText: 'Conflict' },
    );
    await stabiliser(fixture);
    expect(element.querySelector('.confirmation [role="alert"]')?.textContent).toContain(
      'modifiée entre-temps',
    );
  });

  it('cherche le patient puis prend le rendez-vous avec le créneau saisi', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE', []);
    bouton(element, 'Nouveau rendez-vous')!.click();
    await stabiliser(fixture);

    bouton(element, 'Prendre le rendez-vous')!.click();
    await stabiliser(fixture);
    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      'Choisissez d’abord le patient',
    );

    const champ = element.querySelector<HTMLInputElement>('#creation-patient')!;
    champ.value = 'exe';
    champ.dispatchEvent(new Event('input'));
    await new Promise((resolve) => setTimeout(resolve, 350));
    http.expectOne('/api/v1/patients?page=0&taille=8&inclureArchives=false&recherche=exe').flush({
      elements: [
        {
          id: 'pat1',
          nom: 'Exemple',
          prenom: 'Élodie',
          dateNaissance: '1988-03-14',
          statut: 'ACTIF',
        },
      ],
      page: 0,
      taille: 8,
      total: 1,
    });
    await stabiliser(fixture);
    element.querySelector<HTMLButtonElement>('.bouton-resultat')!.click();
    await stabiliser(fixture);
    expect(element.querySelector('.patient-choisi')?.textContent).toContain('Exemple');

    const heureChoisie = element.querySelector<HTMLSelectElement>('#creation-heure')!;
    heureChoisie.value = '10:15';
    heureChoisie.dispatchEvent(new Event('change'));
    element
      .querySelector<HTMLFormElement>('#formulaire-rendez-vous')!
      .dispatchEvent(new Event('submit'));
    const requete = http.expectOne('/api/v1/agenda/rendez-vous');
    expect(requete.request.body).toEqual({
      patientId: 'pat1',
      praticienId: 'p1',
      fauteuilId: 'f1',
      debut: `${JOUR}T10:15`,
      dureeMinutes: 30,
      motif: 'CONSULTATION',
    });
    requete.flush(
      {
        code: 'AGENDA_CRENEAU_INDISPONIBLE',
        detail: 'Ce praticien a déjà un rendez-vous sur ce créneau.',
      },
      { status: 409, statusText: 'Conflict' },
    );
    await stabiliser(fixture);
    expect(element.querySelector('#titre-nouveau-rendez-vous')).not.toBeNull();
    expect(element.textContent).toContain('Ce praticien a déjà un rendez-vous sur ce créneau.');
  });
});

describe('Outils de l’agenda', () => {
  it('lit l’heure et le jour d’une heure locale', () => {
    expect(heure('2027-03-02T09:45:00')).toBe('09:45');
    expect(jourDe('2027-03-02T09:45:00')).toBe('2027-03-02');
  });

  it('décale un jour sans dépendre du fuseau', () => {
    expect(decalerJour('2027-03-01', -1)).toBe('2027-02-28');
    expect(decalerJour('2027-03-27', 2)).toBe('2027-03-29');
    expect(decalerJour('2026-12-31', 1)).toBe('2027-01-01');
  });

  it('écrit les jours et les durées en français', () => {
    expect(jourLisible('2027-03-02')).toBe('mardi 2 mars 2027');
    expect(dureeLisible(15)).toBe('15 min');
    expect(dureeLisible(60)).toBe('1 h');
    expect(dureeLisible(90)).toBe('1 h 30');
  });

  it('donne le jour du cabinet à l’heure de Paris', () => {
    expect(jourDuCabinet(new Date('2027-03-01T23:30:00Z'))).toBe('2027-03-02');
    expect(jourDuCabinet(new Date('2027-07-01T21:59:00Z'))).toBe('2027-07-01');
  });

  it('considère qu’un rendez-vous annulé ou manqué libère son créneau', () => {
    expect(libereLeCreneau('ANNULE')).toBe(true);
    expect(libereLeCreneau('ABSENT')).toBe(true);
    expect(libereLeCreneau('PLANIFIE')).toBe(false);
    expect(libereLeCreneau('TERMINE')).toBe(false);
  });
});
