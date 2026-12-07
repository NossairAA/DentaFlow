import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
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
import { Horaires } from './disponibilites';

/** Un mardi lointain : aucun créneau n'est dans le passé. */
const JOUR = '2031-03-04';

const HORAIRES: Horaires = {
  jours: [
    { jour: 'TUESDAY', plages: [{ debut: '08:30:00', fin: '19:00:00' }] },
    { jour: 'WEDNESDAY', plages: [{ debut: '08:30:00', fin: '19:00:00' }] },
  ],
  pasMinutes: 15,
  dureeMaximaleMinutes: 240,
};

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

const FAUTEUILS: Fauteuil[] = [
  { id: 'f1', libelle: 'Fauteuil 1', actif: true, version: 0 },
  { id: 'f2', libelle: 'Fauteuil 2', actif: true, version: 0 },
];

function rendezVous(
  statut: RendezVous['statut'],
  id = 'r1',
  debut = '10:00',
  fin = '10:30',
): RendezVous {
  return {
    id,
    patient: { id: `patient-${id}`, nom: 'Exemple', prenom: 'Élodie' },
    praticienId: 'p1',
    fauteuilId: 'f1',
    debut: '',
    fin: '',
    debutLocal: `${JOUR}T${debut}:00`,
    finLocal: `${JOUR}T${fin}:00`,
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
  for (let tour = 0; tour < 3; tour++) {
    await fixture.whenStable();
    fixture.detectChanges();
  }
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
      .expectOne(`/api/v1/agenda/rendez-vous?du=${JOUR}&au=${JOUR}`)
      .flush({ du: JOUR, au: JOUR, rendezVous: journee });
    http.expectOne('/api/v1/agenda/horaires').flush(HORAIRES);
    http.expectOne('/api/v1/agenda/praticiens').flush(PRATICIENS);
    http.expectOne('/api/v1/agenda/fauteuils').flush(FAUTEUILS);
    await stabiliser(fixture);
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  async function ouvrirSemaine(journee: RendezVous[]) {
    const session = TestBed.inject(SessionService);
    const chargement = session.charger();
    http
      .expectOne('/api/v1/session')
      .flush({ authentifie: true, etape: 'COMPLETE', utilisateur: utilisateur('SECRETAIRE') });
    await chargement;
    const fixture = TestBed.createComponent(Agenda);
    fixture.componentRef.setInput('jour', JOUR);
    fixture.componentRef.setInput('vue', 'semaine');
    fixture.detectChanges();
    http
      .expectOne('/api/v1/agenda/rendez-vous?du=2031-03-03&au=2031-03-09')
      .flush({ du: '2031-03-03', au: '2031-03-09', rendezVous: journee });
    http.expectOne('/api/v1/agenda/horaires').flush(HORAIRES);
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

  function bloc(element: HTMLElement, patient = 'Exemple Élodie'): HTMLButtonElement {
    return Array.from(element.querySelectorAll<HTMLButtonElement>('.bloc-rdv')).find((b) =>
      b.textContent?.replace(/\s+/g, ' ').includes(patient),
    )!;
  }

  it('place les rendez-vous dans une grille horaire, une colonne par praticien actif', async () => {
    const { element } = await ouvrir('SECRETAIRE', [
      rendezVous('PLANIFIE'),
      rendezVous('ANNULE', 'r2', '11:00', '11:30'),
    ]);
    expect(element.querySelector('#titre-periode')?.textContent).toContain('mardi 4 mars 2031');
    const entetes = element.querySelectorAll('.grille-entete');
    expect(entetes).toHaveLength(1);
    expect(entetes[0]?.textContent).toContain('Dr Claire Fictive');
    expect(element.querySelectorAll('.bloc-rdv')).toHaveLength(1);
    const premier = element.querySelector<HTMLElement>('.bloc-rdv')!;
    expect(premier.textContent).toContain('10:00');
    expect(premier.textContent).toContain('10:00 à 10:30, Contrôle');
    expect(premier.textContent).toContain(', Planifié');
    // 10:00 se trouve six quarts d'heure après 8:30, à 1,5 rem le quart d'heure, avec un espace
    // de 0,125 rem entre deux rendez-vous.
    expect(premier.style.top).toBe('9.0625rem');
    expect(premier.style.height).toBe('2.875rem');
    expect(element.querySelector('.agenda-resume [role="status"]')?.textContent).toContain(
      '1 rendez-vous',
    );
    expect(bouton(element, 'annulés ou manqués (1)')).toBeDefined();
  });

  it('ouvre la prise de rendez-vous préremplie depuis un créneau libre', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE', [rendezVous('PLANIFIE')]);
    const libres = Array.from(element.querySelectorAll<HTMLButtonElement>('.case-libre'));
    expect(libres.some((c) => c.textContent?.includes('10:00'))).toBe(false);
    libres.find((c) => c.textContent?.includes('14:15'))!.click();
    await stabiliser(fixture);

    expect(element.querySelector('#titre-panneau')?.textContent).toContain('Nouveau rendez-vous');
    expect(element.querySelector<HTMLSelectElement>('#creation-heure')!.value).toBe('14:15');
    expect(element.querySelector<HTMLInputElement>('#creation-date')!.value).toBe(JOUR);
    expect(element.querySelector('.bloc-apercu')?.textContent).toContain('Nouveau rendez-vous');

    bouton(element, 'Prendre le rendez-vous')!.click();
    await stabiliser(fixture);
    expect(element.querySelector('.panneau-agenda [role="alert"]')?.textContent).toContain(
      'Choisissez d’abord le patient',
    );
  });

  it('cherche le patient puis prend le rendez-vous et affiche le refus du serveur', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE', []);
    bouton(element, 'Nouveau rendez-vous')!.click();
    await stabiliser(fixture);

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
    expect(element.querySelector('#titre-panneau')?.textContent).toContain('Nouveau rendez-vous');
    expect(element.querySelector('.panneau-agenda [role="alert"]')?.textContent).toContain(
      'Ce praticien a déjà un rendez-vous sur ce créneau.',
    );
  });

  it('présente le rendez-vous choisi avec les actions de son statut et du rôle', async () => {
    const secretaire = await ouvrir('SECRETAIRE', [rendezVous('ARRIVE')]);
    bloc(secretaire.element).click();
    await stabiliser(secretaire.fixture);
    const panneau = secretaire.element.querySelector('.panneau-agenda')!;
    expect(panneau.textContent).toContain('Élodie Exemple');
    expect(panneau.textContent).toContain('Arrivé');
    expect(bouton(secretaire.element, 'Commencer le soin')).toBeUndefined();
    expect(panneau.textContent).toContain('Le dentiste ou l’assistant commence le soin.');
  });

  it('envoie la version lue avec une transition puis recharge la journée', async () => {
    const { fixture, element } = await ouvrir('DENTISTE', [rendezVous('EN_COURS')]);
    bloc(element).click();
    await stabiliser(fixture);
    bouton(element, 'Terminer le rendez-vous')!.click();
    const requete = http.expectOne('/api/v1/agenda/rendez-vous/r1/fin');
    expect(requete.request.body).toEqual({ version: 4 });
    requete.flush(rendezVous('TERMINE'));
    await fixture.whenStable();
    http
      .expectOne(`/api/v1/agenda/rendez-vous?du=${JOUR}&au=${JOUR}`)
      .flush({ du: JOUR, au: JOUR, rendezVous: [rendezVous('TERMINE')] });
    await stabiliser(fixture);
    expect(element.querySelector('.message-succes')?.textContent).toContain('Rendez-vous terminé');
    expect(element.querySelector('.bloc-termine')).not.toBeNull();
    // Le panneau cherche la facture, émise juste après la fin du rendez-vous.
    http
      .expectOne('/api/v1/rendez-vous/r1/facture')
      .flush({ id: 'f1', numero: 'F-2026-000001', etat: 'EMISE', resteDu: 12 });
    // Le dentiste peut ajouter un acte oublié pendant 7 jours.
    http.expectOne('/api/v1/patients/patient-r1/rendez-vous/r1/ajout-acte').flush({
      possible: true,
      dateSoin: JOUR,
      ouvertJusquAu: '2026-12-09T17:30:00Z',
      raison: null,
    });
    await stabiliser(fixture);
    expect(
      element.querySelector('.panneau-agenda a[href="/facturation/f1"]')?.textContent,
    ).toContain('Facture F-2026-000001');
    expect(element.querySelector('.panneau-agenda')?.textContent).toContain(
      'Ajouter un acte oublié',
    );
  });

  it('demande la cause avant d’annuler et affiche le refus du serveur', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE', [rendezVous('PLANIFIE')]);
    bloc(element).click();
    await stabiliser(fixture);
    bouton(element, 'Annuler le rendez-vous')!.click();
    await stabiliser(fixture);
    element.querySelectorAll<HTMLInputElement>('input[name="cause"]')[1]!.click();
    bouton(element, 'Confirmer l’annulation')!.click();
    const requete = http.expectOne('/api/v1/agenda/rendez-vous/r1/annulation');
    expect(requete.request.body).toEqual({ cause: 'CABINET', version: 4 });
    requete.flush(
      { code: 'MODIFICATION_CONCURRENTE', detail: 'La donnée a été modifiée entre-temps.' },
      { status: 409, statusText: 'Conflict' },
    );
    await stabiliser(fixture);
    expect(element.querySelector('.panneau-agenda [role="alert"]')?.textContent).toContain(
      'modifiée entre-temps',
    );
  });

  it('montre en vert les seules places possibles puis déplace au créneau cliqué', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE', [
      rendezVous('PLANIFIE'),
      rendezVous('PLANIFIE', 'r2', '11:00', '12:00'),
    ]);
    bloc(element).click();
    await stabiliser(fixture);
    bouton(element, 'Déplacer')!.click();
    await stabiliser(fixture);

    expect(element.querySelector('.bandeau-deplacement')?.textContent).toContain(
      'Déplacement en cours',
    );
    expect(element.querySelectorAll('.case-libre')).toHaveLength(0);
    const places = Array.from(element.querySelectorAll<HTMLButtonElement>('.case-disponible')).map(
      (c) => c.textContent?.trim(),
    );
    expect(places).toContain('10:00');
    expect(places).toContain('10:30');
    expect(places).not.toContain('10:45');
    expect(places).not.toContain('11:30');
    expect(places).toContain('12:00');
    expect(places).not.toContain('18:45');

    Array.from(element.querySelectorAll<HTMLButtonElement>('.case-disponible'))
      .find((c) => c.textContent?.trim() === '15:30')!
      .click();
    await stabiliser(fixture);
    expect(element.querySelector('.recapitulatif-deplacement')?.textContent).toContain('15:30');
    expect(element.querySelector('.bloc-apercu')?.textContent).toContain('Nouvelle place');

    element.querySelector<HTMLButtonElement>('#confirmer-deplacement')!.click();
    const requete = http.expectOne('/api/v1/agenda/rendez-vous/r1');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({
      praticienId: 'p1',
      fauteuilId: 'f1',
      debut: `${JOUR}T15:30`,
      dureeMinutes: 30,
      motif: 'CONTROLE',
      version: 4,
    });
    requete.flush({ ...rendezVous('PLANIFIE', 'r1', '15:30', '16:00'), version: 5 });
    await fixture.whenStable();
    http.expectOne(`/api/v1/agenda/rendez-vous?du=${JOUR}&au=${JOUR}`).flush({
      du: JOUR,
      au: JOUR,
      rendezVous: [
        { ...rendezVous('PLANIFIE', 'r1', '15:30', '16:00'), version: 5 },
        rendezVous('PLANIFIE', 'r2', '11:00', '12:00'),
      ],
    });
    await stabiliser(fixture);
    expect(element.querySelector('.bandeau-deplacement')).toBeNull();
    expect(element.querySelector('.message-succes')?.textContent).toContain('Rendez-vous déplacé');
    expect(element.querySelector('#titre-panneau')?.textContent).toContain('Élodie Exemple');
  });

  it('abandonne le déplacement avec Échap', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE', [rendezVous('PLANIFIE')]);
    bloc(element).click();
    await stabiliser(fixture);
    bouton(element, 'Déplacer')!.click();
    await stabiliser(fixture);
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    await stabiliser(fixture);
    expect(element.querySelector('.bandeau-deplacement')).toBeNull();
    expect(element.querySelectorAll('.case-libre').length).toBeGreaterThan(0);
  });
  it('affiche une semaine du praticien, un jour ouvert par colonne', async () => {
    const mercredi = {
      ...rendezVous('PLANIFIE', 'r2', '11:00', '12:00'),
      debutLocal: '2031-03-05T11:00:00',
      finLocal: '2031-03-05T12:00:00',
      dureeMinutes: 60,
    };
    const { element } = await ouvrirSemaine([rendezVous('PLANIFIE'), mercredi]);
    expect(element.querySelector('#titre-periode')?.textContent).toContain('4 au 5 mars 2031');
    const numeros = Array.from(element.querySelectorAll('.grille-entete-numero')).map((n) =>
      n.textContent?.trim(),
    );
    expect(numeros).toEqual(['4', '5']);
    expect(element.querySelectorAll('.bloc-rdv')).toHaveLength(2);
    expect(element.querySelector('.bloc-taille-m')?.textContent).toContain('Contrôle, Fauteuil 1');
    expect(element.querySelector<HTMLSelectElement>('#filtre-praticien')!.value).toBe('p1');
    expect(
      element.querySelector('.agenda-resume [role="status"]')?.textContent?.replace(/\s+/g, ' '),
    ).toContain('2 rendez-vous pour Dr Claire Fictive');
  });

  it('déplace un rendez-vous vers un autre jour de la semaine', async () => {
    const { fixture, element } = await ouvrirSemaine([rendezVous('PLANIFIE')]);
    bloc(element).click();
    await stabiliser(fixture);
    bouton(element, 'Déplacer')!.click();
    await stabiliser(fixture);
    const colonnes = element.querySelectorAll('.grille-colonne');
    expect(colonnes).toHaveLength(2);
    Array.from(colonnes[1]!.querySelectorAll<HTMLButtonElement>('.case-disponible'))
      .find((c) => c.textContent?.trim() === '14:00')!
      .click();
    await stabiliser(fixture);
    expect(element.querySelector<HTMLSelectElement>('#deplacement-jour')!.value).toBe('2031-03-05');
    element.querySelector<HTMLButtonElement>('#confirmer-deplacement')!.click();
    const requete = http.expectOne('/api/v1/agenda/rendez-vous/r1');
    expect(requete.request.body.debut).toBe('2031-03-05T14:00');
    requete.flush(rendezVous('PLANIFIE'));
    await fixture.whenStable();
    http
      .expectOne('/api/v1/agenda/rendez-vous?du=2031-03-03&au=2031-03-09')
      .flush({ du: '2031-03-03', au: '2031-03-09', rendezVous: [] });
    await stabiliser(fixture);
    expect(element.querySelector('.message-succes')?.textContent).toContain(
      'Rendez-vous déplacé au mer. 5 mars 2031 à 14:00',
    );
  });

  it('choisit la durée en glissant sur des créneaux libres', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE', [
      rendezVous('PLANIFIE', 'r1', '15:00', '15:30'),
    ]);
    const cases = Array.from(element.querySelectorAll<HTMLButtonElement>('.case-libre'));
    const case1400 = cases.find((c) => c.textContent?.trim() === '14:00')!;
    case1400.dispatchEvent(new MouseEvent('pointerdown', { button: 0, bubbles: true }));
    cases
      .find((c) => c.textContent?.trim() === '14:45')!
      .dispatchEvent(new MouseEvent('pointerenter'));
    await stabiliser(fixture);
    expect(element.querySelector('.bloc-apercu')?.textContent).toContain('14:00 à 15:00');
    // Le glissement s'arrête au rendez-vous de 15:00.
    cases
      .find((c) => c.textContent?.trim() === '15:45')!
      .dispatchEvent(new MouseEvent('pointerenter'));
    document.dispatchEvent(new MouseEvent('pointerup'));
    case1400.click();
    await stabiliser(fixture);
    expect(element.querySelector('#titre-panneau')?.textContent).toContain('Nouveau rendez-vous');
    expect(element.querySelector<HTMLSelectElement>('#creation-heure')!.value).toBe('14:00');
    expect(
      element.querySelector<HTMLSelectElement>('#creation-duree')!.selectedOptions[0]?.textContent,
    ).toContain('1 h');
  });

  it('navigue au clavier et par le mini-calendrier', async () => {
    const { fixture, element } = await ouvrir('SECRETAIRE', []);
    const navigation = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    document.body.dispatchEvent(new KeyboardEvent('keydown', { key: 's', bubbles: true }));
    expect(navigation).toHaveBeenLastCalledWith([], {
      queryParams: { vue: 'semaine', jour: JOUR, patient: null },
      queryParamsHandling: 'merge',
    });
    document.body.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }));
    expect(navigation.mock.lastCall?.[1]?.queryParams).toEqual({
      jour: '2031-03-05',
      patient: null,
    });

    element.querySelector<HTMLButtonElement>('#titre-periode')!.click();
    await stabiliser(fixture);
    const douze = Array.from(
      element.querySelectorAll<HTMLButtonElement>('.mini-calendrier-jour'),
    ).find((b) => b.getAttribute('aria-label') === 'mercredi 12 mars 2031')!;
    douze.click();
    await stabiliser(fixture);
    expect(navigation.mock.lastCall?.[1]?.queryParams).toEqual({
      jour: '2031-03-12',
      patient: null,
    });
    expect(element.querySelector('.popover-calendrier')).toBeNull();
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
