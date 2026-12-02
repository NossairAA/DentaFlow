import { RendezVous, libereLeCreneau } from './agenda.service';

/** Horaires du cabinet tels que l'API les expose (`GET /api/v1/agenda/horaires`). */
export interface Horaires {
  readonly jours: readonly {
    readonly jour: JourSemaine;
    readonly plages: readonly { readonly debut: string; readonly fin: string }[];
  }[];
  readonly pasMinutes: number;
  readonly dureeMaximaleMinutes: number;
}

export type JourSemaine =
  'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

const JOURS: readonly JourSemaine[] = [
  'SUNDAY',
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
];

/** Intervalle semi-ouvert `[debut, fin)` en minutes depuis minuit, heure du cabinet. */
export interface Intervalle {
  readonly debut: number;
  readonly fin: number;
}

/** Créneau où le rendez-vous déplacé tient entièrement, avec le fauteuil proposé. */
export interface CreneauDisponible {
  readonly debut: number;
  readonly fauteuilId: string;
}

/** Minutes depuis minuit d'une heure `HH:mm`, `HH:mm:ss` ou d'une heure locale `AAAA-MM-JJTHH:mm`. */
export function minutes(heure: string): number {
  const texte = heure.includes('T') ? heure.substring(11, 16) : heure.substring(0, 5);
  const [h, m] = texte.split(':').map(Number);
  return h! * 60 + m!;
}

/** Heure `HH:mm` de minutes depuis minuit. */
export function heureDe(total: number): string {
  return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
}

/** Jour de la semaine d'un jour civil ISO, sans dépendre du fuseau du navigateur. */
export function jourSemaine(jour: string): JourSemaine {
  return JOURS[new Date(`${jour}T00:00:00Z`).getUTCDay()]!;
}

/** Plages d'ouverture d'un jour civil, triées. Vide si le cabinet est fermé. */
export function plagesDuJour(horaires: Horaires, jour: string): Intervalle[] {
  const semaine = jourSemaine(jour);
  return (horaires.jours.find((ouvert) => ouvert.jour === semaine)?.plages ?? [])
    .map((plage) => ({ debut: minutes(plage.debut), fin: minutes(plage.fin) }))
    .sort((a, b) => a.debut - b.debut);
}

/** Étendue de la grille : de la première ouverture à la dernière fermeture, ou null si fermé. */
export function etendue(plages: readonly Intervalle[]): Intervalle | null {
  if (plages.length === 0) {
    return null;
  }
  return {
    debut: Math.min(...plages.map((plage) => plage.debut)),
    fin: Math.max(...plages.map((plage) => plage.fin)),
  };
}

/** Intervalle occupé par un rendez-vous dans la journée affichée. */
export function intervalleDe(rdv: RendezVous): Intervalle {
  return { debut: minutes(rdv.debutLocal), fin: minutes(rdv.finLocal) };
}

function chevauche(a: Intervalle, b: Intervalle): boolean {
  return a.debut < b.fin && b.debut < a.fin;
}

/** Rendez-vous qui occupent leur créneau : les annulés et les absents le libèrent. */
export function actifs(rendezVous: readonly RendezVous[]): RendezVous[] {
  return rendezVous.filter((rdv) => !libereLeCreneau(rdv.statut));
}

/**
 * Quarts d'heure libres d'un praticien pour une prise : ouverts, commençant après `apres`, sans
 * rendez-vous actif.
 * Renvoie le début de chaque quart d'heure libre.
 */
export function quartsLibres(
  plages: readonly Intervalle[],
  rendezVous: readonly RendezVous[],
  praticienId: string,
  pas: number,
  apres: number | null,
): number[] {
  const occupes = actifs(rendezVous)
    .filter((rdv) => rdv.praticienId === praticienId)
    .map(intervalleDe);
  const libres: number[] = [];
  for (const plage of plages) {
    for (let debut = plage.debut; debut + pas <= plage.fin; debut += pas) {
      const quart = { debut, fin: debut + pas };
      if ((apres === null || debut > apres) && !occupes.some((o) => chevauche(o, quart))) {
        libres.push(debut);
      }
    }
  }
  return libres;
}

/**
 * Débuts possibles pour déplacer un rendez-vous chez un praticien, ce jour-là : le rendez-vous tient
 * dans une plage, commence strictement après `apres`, et ni le praticien, ni le patient, ni au moins un fauteuil
 * actif ne sont occupés. Le fauteuil actuel est gardé quand il est libre. Le rendez-vous déplacé ne
 * se gêne pas lui-même. La base reste seule juge : un collègue peut réserver entre-temps.
 */
export function creneauxPourDeplacer(options: {
  readonly plages: readonly Intervalle[];
  readonly rendezVous: readonly RendezVous[];
  readonly deplace: RendezVous;
  readonly praticienId: string;
  readonly fauteuils: readonly string[];
  readonly pas: number;
  readonly apres: number | null;
}): CreneauDisponible[] {
  const { plages, deplace, praticienId, pas, apres } = options;
  const autres = actifs(options.rendezVous).filter((rdv) => rdv.id !== deplace.id);
  const praticien = autres.filter((rdv) => rdv.praticienId === praticienId).map(intervalleDe);
  const patient = autres
    .filter((rdv) => deplace.patient !== null && rdv.patient?.id === deplace.patient.id)
    .map(intervalleDe);
  const fauteuils = [
    ...options.fauteuils.filter((id) => id === deplace.fauteuilId),
    ...options.fauteuils.filter((id) => id !== deplace.fauteuilId),
  ];
  const resultat: CreneauDisponible[] = [];
  for (const plage of plages) {
    for (let debut = plage.debut; debut + deplace.dureeMinutes <= plage.fin; debut += pas) {
      const cible = { debut, fin: debut + deplace.dureeMinutes };
      if (
        (apres !== null && debut <= apres) ||
        praticien.some((o) => chevauche(o, cible)) ||
        patient.some((o) => chevauche(o, cible))
      ) {
        continue;
      }
      const fauteuil = fauteuils.find(
        (id) => !autres.some((rdv) => rdv.fauteuilId === id && chevauche(intervalleDe(rdv), cible)),
      );
      if (fauteuil) {
        resultat.push({ debut, fauteuilId: fauteuil });
      }
    }
  }
  return resultat;
}

/** Fauteuils actifs libres sur l'intervalle, en excluant éventuellement un rendez-vous. */
export function fauteuilsLibres(
  rendezVous: readonly RendezVous[],
  fauteuils: readonly string[],
  intervalle: Intervalle,
  sauf: string | null,
): string[] {
  const autres = actifs(rendezVous).filter((rdv) => rdv.id !== sauf);
  return fauteuils.filter(
    (id) =>
      !autres.some((rdv) => rdv.fauteuilId === id && chevauche(intervalleDe(rdv), intervalle)),
  );
}

/** Minute courante à l'heure de Paris, ou null si le jour affiché n'est pas aujourd'hui. */
export function minuteCourante(jour: string, aujourdhui: string, reference: Date): number | null {
  if (jour !== aujourdhui) {
    return null;
  }
  const texte = new Intl.DateTimeFormat('fr-FR', {
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
    timeZone: 'Europe/Paris',
  }).format(reference);
  return minutes(texte);
}

/** Borne inférieure des créneaux : rien avant maintenant pour aujourd'hui, rien du tout dans le passé. */
export function bornePassee(
  jour: string,
  aujourdhui: string,
  maintenant: number | null,
): number | null {
  if (jour < aujourdhui) {
    return Number.POSITIVE_INFINITY;
  }
  return jour === aujourdhui ? maintenant : null;
}

/** Lundi de la semaine d'un jour civil ISO. La semaine commence le lundi, comme en France. */
export function lundiDe(jour: string): string {
  const date = new Date(`${jour}T00:00:00Z`);
  const decalage = (date.getUTCDay() + 6) % 7;
  date.setUTCDate(date.getUTCDate() - decalage);
  return date.toISOString().substring(0, 10);
}

/** Les sept jours civils d'une semaine, du lundi au dimanche. */
export function semaineDe(jour: string): string[] {
  const lundi = new Date(`${lundiDe(jour)}T00:00:00Z`);
  return Array.from({ length: 7 }, (_, indice) => {
    const date = new Date(lundi);
    date.setUTCDate(lundi.getUTCDate() + indice);
    return date.toISOString().substring(0, 10);
  });
}

/** Jours ouverts d'une semaine. Si le cabinet n'ouvre aucun jour, toute la semaine. */
export function joursOuverts(horaires: Horaires, jours: readonly string[]): string[] {
  const ouverts = jours.filter((jour) => plagesDuJour(horaires, jour).length > 0);
  return ouverts.length > 0 ? ouverts : [...jours];
}

/** Parties de l'étendue de la grille où le cabinet est fermé ce jour-là : avant, entre, après. */
export function fermeturesDans(plages: readonly Intervalle[], bornes: Intervalle): Intervalle[] {
  const fermetures: Intervalle[] = [];
  let curseur = bornes.debut;
  for (const plage of plages) {
    if (plage.debut > curseur) {
      fermetures.push({ debut: curseur, fin: Math.min(plage.debut, bornes.fin) });
    }
    curseur = Math.max(curseur, plage.fin);
  }
  if (curseur < bornes.fin) {
    fermetures.push({ debut: curseur, fin: bornes.fin });
  }
  return fermetures.filter((fermeture) => fermeture.fin > fermeture.debut);
}

/**
 * Semaines d'un mois pour un mini-calendrier : lignes de sept jours du lundi au dimanche, en
 * débordant sur les mois voisins pour compléter la première et la dernière ligne.
 */
export function grilleDuMois(annee: number, mois: number): string[][] {
  const premier = `${annee}-${String(mois).padStart(2, '0')}-01`;
  const dernier = new Date(Date.UTC(annee, mois, 0)).toISOString().substring(0, 10);
  const semaines: string[][] = [];
  let lundi = lundiDe(premier);
  while (lundi <= dernier) {
    semaines.push(semaineDe(lundi));
    const suivant = new Date(`${lundi}T00:00:00Z`);
    suivant.setUTCDate(suivant.getUTCDate() + 7);
    lundi = suivant.toISOString().substring(0, 10);
  }
  return semaines;
}

/** Vrai si le rendez-vous est déjà passé à l'instant de référence. */
export function estPasse(
  rdv: { readonly finLocal: string },
  aujourdhui: string,
  maintenant: number | null,
): boolean {
  const jour = rdv.finLocal.substring(0, 10);
  if (jour !== aujourdhui) {
    return jour < aujourdhui;
  }
  return maintenant !== null && minutes(rdv.finLocal) <= maintenant;
}
