import { RendezVous } from './agenda.service';
import {
  Horaires,
  bornePassee,
  estPasse,
  fermeturesDans,
  grilleDuMois,
  joursOuverts,
  lundiDe,
  semaineDe,
  creneauxPourDeplacer,
  etendue,
  fauteuilsLibres,
  heureDe,
  jourSemaine,
  minuteCourante,
  minutes,
  plagesDuJour,
  quartsLibres,
} from './disponibilites';

const HORAIRES: Horaires = {
  jours: [
    {
      jour: 'TUESDAY',
      plages: [
        { debut: '14:00:00', fin: '18:00:00' },
        { debut: '08:30:00', fin: '12:00:00' },
      ],
    },
    { jour: 'SATURDAY', plages: [{ debut: '09:00:00', fin: '13:00:00' }] },
  ],
  pasMinutes: 15,
  dureeMaximaleMinutes: 240,
};

/** Mardi 2 mars 2027. */
const MARDI = '2027-03-02';

function rdv(
  id: string,
  debut: string,
  fin: string,
  options: Partial<Pick<RendezVous, 'praticienId' | 'fauteuilId' | 'statut'>> & {
    patient?: string;
  } = {},
): RendezVous {
  const duree = minutes(fin) - minutes(debut);
  return {
    id,
    patient: { id: options.patient ?? `patient-${id}`, nom: 'Exemple', prenom: 'Fictif' },
    praticienId: options.praticienId ?? 'p1',
    fauteuilId: options.fauteuilId ?? 'f1',
    debut: '',
    fin: '',
    debutLocal: `${MARDI}T${debut}:00`,
    finLocal: `${MARDI}T${fin}:00`,
    dureeMinutes: duree,
    motif: 'SOIN',
    statut: options.statut ?? 'PLANIFIE',
    causeAnnulation: null,
    annuleParNom: null,
    version: 0,
  };
}

describe('Disponibilités de l’agenda', () => {
  it('convertit les heures en minutes et inversement', () => {
    expect(minutes('08:30')).toBe(510);
    expect(minutes('08:30:00')).toBe(510);
    expect(minutes('2027-03-02T14:45:00')).toBe(885);
    expect(heureDe(885)).toBe('14:45');
    expect(heureDe(5)).toBe('00:05');
  });

  it('lit les plages du jour, triées, et l’étendue de la grille', () => {
    expect(jourSemaine(MARDI)).toBe('TUESDAY');
    expect(jourSemaine('2027-03-07')).toBe('SUNDAY');
    const plages = plagesDuJour(HORAIRES, MARDI);
    expect(plages).toEqual([
      { debut: 510, fin: 720 },
      { debut: 840, fin: 1080 },
    ]);
    expect(etendue(plages)).toEqual({ debut: 510, fin: 1080 });
    expect(plagesDuJour(HORAIRES, '2027-03-07')).toEqual([]);
    expect(etendue([])).toBeNull();
  });

  it('propose les quarts d’heure libres du praticien, hors pause et hors passé', () => {
    const plages = plagesDuJour(HORAIRES, MARDI);
    const journee = [
      rdv('a', '09:00', '09:30'),
      rdv('b', '10:00', '10:15', { statut: 'ANNULE' }),
      rdv('c', '08:30', '09:00', { praticienId: 'p2' }),
    ];
    const libres = quartsLibres(plages, journee, 'p1', 15, null).map(heureDe);
    expect(libres).toContain('08:30');
    expect(libres).not.toContain('09:00');
    expect(libres).not.toContain('09:15');
    expect(libres).toContain('09:30');
    expect(libres).toContain('10:00');
    expect(libres).toContain('11:45');
    expect(libres).not.toContain('12:00');
    expect(libres).not.toContain('13:45');
    expect(libres).toContain('14:00');
    expect(libres.at(-1)).toBe('17:45');

    const apresDixHeures = quartsLibres(plages, journee, 'p1', 15, 600).map(heureDe);
    expect(apresDixHeures[0]).toBe('10:15');
    expect(quartsLibres(plages, journee, 'p1', 15, Number.POSITIVE_INFINITY)).toEqual([]);
  });

  it('ne propose pour un déplacement que les places où le rendez-vous tient entièrement', () => {
    const plages = plagesDuJour(HORAIRES, MARDI);
    const deplace = rdv('d', '09:00', '10:00');
    const journee = [deplace, rdv('e', '10:30', '11:00'), rdv('f', '11:30', '12:00')];
    const places = creneauxPourDeplacer({
      plages,
      rendezVous: journee,
      deplace,
      praticienId: 'p1',
      fauteuils: ['f1', 'f2'],
      pas: 15,
      apres: null,
    }).map((place) => heureDe(place.debut));

    // Le rendez-vous déplacé ne se gêne pas lui-même.
    expect(places).toContain('09:00');
    expect(places).toContain('09:30');
    expect(places).not.toContain('09:45');
    expect(places).not.toContain('10:30');
    // Une heure ne tient pas entre 11:00 et 11:30, ni à cheval sur la pause.
    expect(places).not.toContain('11:00');
    expect(places).not.toContain('11:15');
    expect(places).toContain('14:00');
    expect(places).toContain('17:00');
    expect(places).not.toContain('17:15');
  });

  it('écarte les places où le patient est occupé chez un autre praticien', () => {
    const plages = plagesDuJour(HORAIRES, MARDI);
    const deplace = rdv('d', '09:00', '09:30', { patient: 'alice' });
    const ailleurs = rdv('g', '14:00', '14:30', {
      praticienId: 'p2',
      patient: 'alice',
      fauteuilId: 'f2',
    });
    const places = creneauxPourDeplacer({
      plages,
      rendezVous: [deplace, ailleurs],
      deplace,
      praticienId: 'p1',
      fauteuils: ['f1', 'f2'],
      pas: 15,
      apres: null,
    }).map((place) => heureDe(place.debut));
    expect(places).not.toContain('13:45');
    expect(places).not.toContain('14:00');
    expect(places).not.toContain('14:15');
    expect(places).toContain('14:30');
  });

  it('garde le fauteuil actuel s’il est libre, sinon en propose un autre, sinon écarte la place', () => {
    const plages = [{ debut: 540, fin: 660 }];
    const deplace = rdv('d', '09:00', '09:30', { fauteuilId: 'f2' });
    const journee = [
      deplace,
      rdv('h', '10:00', '10:30', { praticienId: 'p2', fauteuilId: 'f2' }),
      rdv('i', '10:30', '11:00', { praticienId: 'p2', fauteuilId: 'f2' }),
      rdv('j', '10:30', '11:00', { praticienId: 'p3', fauteuilId: 'f1' }),
    ];
    const places = creneauxPourDeplacer({
      plages,
      rendezVous: journee,
      deplace,
      praticienId: 'p1',
      fauteuils: ['f1', 'f2'],
      pas: 15,
      apres: null,
    });
    const parHeure = new Map(places.map((place) => [heureDe(place.debut), place.fauteuilId]));
    expect(parHeure.get('09:00')).toBe('f2');
    expect(parHeure.get('10:00')).toBe('f1');
    expect(parHeure.has('10:30')).toBe(false);
  });

  it('ne propose aucune place dans le passé ni chez un praticien sans place', () => {
    const plages = [{ debut: 540, fin: 600 }];
    const deplace = rdv('d', '09:00', '09:30');
    const options = {
      plages,
      rendezVous: [deplace],
      deplace,
      praticienId: 'p1',
      fauteuils: ['f1'],
      pas: 15,
    };
    expect(creneauxPourDeplacer({ ...options, apres: 555 }).map((p) => heureDe(p.debut))).toEqual([
      '09:30',
    ]);
    expect(creneauxPourDeplacer({ ...options, fauteuils: [], apres: null })).toEqual([]);
  });

  it('liste les fauteuils libres sur un intervalle', () => {
    const journee = [
      rdv('a', '09:00', '09:30', { fauteuilId: 'f1' }),
      rdv('b', '09:00', '09:30', { fauteuilId: 'f2', statut: 'ABSENT' }),
    ];
    expect(fauteuilsLibres(journee, ['f1', 'f2', 'f3'], { debut: 540, fin: 570 }, null)).toEqual([
      'f2',
      'f3',
    ]);
    expect(fauteuilsLibres(journee, ['f1', 'f2'], { debut: 540, fin: 570 }, 'a')).toEqual([
      'f1',
      'f2',
    ]);
    expect(fauteuilsLibres(journee, ['f1'], { debut: 570, fin: 600 }, null)).toEqual(['f1']);
  });

  it('situe l’heure courante à Paris et borne les créneaux passés', () => {
    const reference = new Date('2027-03-02T09:20:00Z');
    expect(minuteCourante(MARDI, MARDI, reference)).toBe(620);
    expect(minuteCourante('2027-03-03', MARDI, reference)).toBeNull();
    expect(bornePassee(MARDI, MARDI, 620)).toBe(620);
    expect(bornePassee('2027-03-01', MARDI, null)).toBe(Number.POSITIVE_INFINITY);
    expect(bornePassee('2027-03-05', MARDI, null)).toBeNull();
  });

  it('calcule la semaine du lundi au dimanche et ses jours ouverts', () => {
    expect(lundiDe(MARDI)).toBe('2027-03-01');
    expect(lundiDe('2027-03-07')).toBe('2027-03-01');
    expect(lundiDe('2027-03-01')).toBe('2027-03-01');
    expect(semaineDe(MARDI)).toEqual([
      '2027-03-01',
      '2027-03-02',
      '2027-03-03',
      '2027-03-04',
      '2027-03-05',
      '2027-03-06',
      '2027-03-07',
    ]);
    expect(joursOuverts(HORAIRES, semaineDe(MARDI))).toEqual(['2027-03-02', '2027-03-06']);
    expect(joursOuverts({ ...HORAIRES, jours: [] }, ['2027-03-01'])).toEqual(['2027-03-01']);
  });

  it('hachure ce qui est fermé dans l’étendue de la grille', () => {
    const bornes = { debut: 480, fin: 1140 };
    expect(fermeturesDans(plagesDuJour(HORAIRES, MARDI), bornes)).toEqual([
      { debut: 480, fin: 510 },
      { debut: 720, fin: 840 },
      { debut: 1080, fin: 1140 },
    ]);
    expect(fermeturesDans([], bornes)).toEqual([bornes]);
    expect(fermeturesDans([bornes], bornes)).toEqual([]);
  });

  it('découpe un mois en semaines complètes', () => {
    const mars = grilleDuMois(2027, 3);
    expect(mars[0]![0]).toBe('2027-03-01');
    expect(mars.at(-1)!.at(-1)).toBe('2027-04-04');
    expect(mars).toHaveLength(5);
    const fevrier2026 = grilleDuMois(2026, 2);
    expect(fevrier2026[0]![0]).toBe('2026-01-26');
    expect(fevrier2026.every((semaine) => semaine.length === 7)).toBe(true);
  });

  it('reconnaît un rendez-vous passé', () => {
    expect(estPasse({ finLocal: '2027-03-01T10:00:00' }, MARDI, 600)).toBe(true);
    expect(estPasse({ finLocal: '2027-03-03T10:00:00' }, MARDI, 600)).toBe(false);
    expect(estPasse({ finLocal: '2027-03-02T10:00:00' }, MARDI, 600)).toBe(true);
    expect(estPasse({ finLocal: '2027-03-02T10:15:00' }, MARDI, 600)).toBe(false);
    expect(estPasse({ finLocal: '2027-03-02T10:15:00' }, MARDI, null)).toBe(false);
  });
});
