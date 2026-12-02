import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Horaires } from './disponibilites';

export type StatutRendezVous = 'PLANIFIE' | 'ARRIVE' | 'EN_COURS' | 'TERMINE' | 'ANNULE' | 'ABSENT';
export type MotifRendezVous =
  'CONSULTATION' | 'CONTROLE' | 'DETARTRAGE' | 'SOIN' | 'URGENCE' | 'CHIRURGIE' | 'AUTRE';
export type CauseAnnulation = 'PATIENT' | 'CABINET';
export type Specialite =
  'OMNIPRATIQUE' | 'ORTHODONTIE' | 'PARODONTOLOGIE' | 'IMPLANTOLOGIE' | 'PEDODONTIE';
/** Transition demandée par un bouton d'action, nommée comme sa route. */
export type Transition = 'arrivee' | 'absence' | 'debut' | 'fin';

export const LIBELLES_STATUTS: Readonly<Record<StatutRendezVous, string>> = {
  PLANIFIE: 'Planifié',
  ARRIVE: 'Arrivé',
  EN_COURS: 'En cours',
  TERMINE: 'Terminé',
  ANNULE: 'Annulé',
  ABSENT: 'Absent',
};

export const LIBELLES_MOTIFS: Readonly<Record<MotifRendezVous, string>> = {
  CONSULTATION: 'Consultation',
  CONTROLE: 'Contrôle',
  DETARTRAGE: 'Détartrage',
  SOIN: 'Soin',
  URGENCE: 'Urgence',
  CHIRURGIE: 'Chirurgie',
  AUTRE: 'Autre',
};

export const LIBELLES_CAUSES: Readonly<Record<CauseAnnulation, string>> = {
  PATIENT: 'Demande du patient',
  CABINET: 'Décision du cabinet',
};

export const LIBELLES_SPECIALITES: Readonly<Record<Specialite, string>> = {
  OMNIPRATIQUE: 'Omnipratique',
  ORTHODONTIE: 'Orthodontie',
  PARODONTOLOGIE: 'Parodontologie',
  IMPLANTOLOGIE: 'Implantologie',
  PEDODONTIE: 'Pédodontie',
};

/** Durées proposées à la saisie, en minutes. Le serveur accepte tout multiple de 15 jusqu'à 240. */
export const DUREES = [15, 30, 45, 60, 90, 120, 180, 240] as const;

export interface Praticien {
  readonly id: string;
  readonly utilisateurId: string;
  readonly nom: string;
  readonly specialite: Specialite;
  readonly actif: boolean;
  readonly version: number;
}

export interface Fauteuil {
  readonly id: string;
  readonly libelle: string;
  readonly actif: boolean;
  readonly version: number;
}

export interface CompteDisponible {
  readonly id: string;
  readonly nomAffiche: string;
}

/** Identité courte du patient, sans donnée médicale. */
export interface PatientCourt {
  readonly id: string;
  readonly nom: string;
  readonly prenom: string;
}

/** Les heures locales sont celles du cabinet (Paris), sans fuseau : AAAA-MM-JJTHH:mm:ss. */
export interface RendezVous {
  readonly id: string;
  readonly patient: PatientCourt | null;
  readonly praticienId: string;
  readonly fauteuilId: string;
  readonly debut: string;
  readonly fin: string;
  readonly debutLocal: string;
  readonly finLocal: string;
  readonly dureeMinutes: number;
  readonly motif: MotifRendezVous;
  readonly statut: StatutRendezVous;
  readonly causeAnnulation: CauseAnnulation | null;
  readonly annuleParNom: string | null;
  readonly version: number;
}

export interface AgendaJour {
  readonly jour: string;
  readonly rendezVous: readonly RendezVous[];
}

/** Créneau saisi : début en heure du cabinet (AAAA-MM-JJTHH:mm). */
export interface SaisieCreneau {
  readonly praticienId: string;
  readonly fauteuilId: string;
  readonly debut: string;
  readonly dureeMinutes: number;
  readonly motif: MotifRendezVous;
}

const URL_AGENDA = '/api/v1/agenda';

/** Chaque lecture et chaque modification d'un rendez-vous est journalisée par le serveur. */
@Injectable({ providedIn: 'root' })
export class AgendaService {
  private readonly http = inject(HttpClient);

  horaires(): Observable<Horaires> {
    return this.http.get<Horaires>(`${URL_AGENDA}/horaires`);
  }

  praticiens(): Observable<Praticien[]> {
    return this.http.get<Praticien[]>(`${URL_AGENDA}/praticiens`);
  }

  fauteuils(): Observable<Fauteuil[]> {
    return this.http.get<Fauteuil[]>(`${URL_AGENDA}/fauteuils`);
  }

  jour(jour: string): Observable<AgendaJour> {
    return this.http.get<AgendaJour>(`${URL_AGENDA}/rendez-vous`, {
      params: new HttpParams().set('jour', jour),
    });
  }

  duPatient(patientId: string): Observable<RendezVous[]> {
    return this.http.get<RendezVous[]>(`${URL_AGENDA}/patients/${patientId}/rendez-vous`);
  }

  planifier(patientId: string, creneau: SaisieCreneau): Observable<RendezVous> {
    return this.http.post<RendezVous>(`${URL_AGENDA}/rendez-vous`, { patientId, ...creneau });
  }

  deplacer(id: string, creneau: SaisieCreneau, version: number): Observable<RendezVous> {
    return this.http.put<RendezVous>(`${URL_AGENDA}/rendez-vous/${id}`, { ...creneau, version });
  }

  annuler(id: string, cause: CauseAnnulation, version: number): Observable<RendezVous> {
    return this.http.post<RendezVous>(`${URL_AGENDA}/rendez-vous/${id}/annulation`, {
      cause,
      version,
    });
  }

  transition(id: string, transition: Transition, version: number): Observable<RendezVous> {
    return this.http.post<RendezVous>(`${URL_AGENDA}/rendez-vous/${id}/${transition}`, {
      version,
    });
  }

  comptesDisponibles(): Observable<CompteDisponible[]> {
    return this.http.get<CompteDisponible[]>(`${URL_AGENDA}/praticiens/comptes-disponibles`);
  }

  creerPraticien(utilisateurId: string, specialite: Specialite): Observable<Praticien> {
    return this.http.post<Praticien>(`${URL_AGENDA}/praticiens`, { utilisateurId, specialite });
  }

  modifierPraticien(
    praticien: Praticien,
    specialite: Specialite,
    actif: boolean,
  ): Observable<Praticien> {
    return this.http.put<Praticien>(`${URL_AGENDA}/praticiens/${praticien.id}`, {
      specialite,
      actif,
      version: praticien.version,
    });
  }

  creerFauteuil(libelle: string): Observable<Fauteuil> {
    return this.http.post<Fauteuil>(`${URL_AGENDA}/fauteuils`, { libelle });
  }

  modifierFauteuil(fauteuil: Fauteuil, libelle: string, actif: boolean): Observable<Fauteuil> {
    return this.http.put<Fauteuil>(`${URL_AGENDA}/fauteuils/${fauteuil.id}`, {
      libelle,
      actif,
      version: fauteuil.version,
    });
  }
}

const FORMAT_JOUR = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
  timeZone: 'UTC',
});

const FORMAT_JOUR_COURT = new Intl.DateTimeFormat('fr-FR', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  year: 'numeric',
  timeZone: 'UTC',
});

/** Heure HH:mm d'une heure locale AAAA-MM-JJTHH:mm:ss. */
export function heure(local: string): string {
  return local.substring(11, 16);
}

/** Jour civil AAAA-MM-JJ d'une heure locale. */
export function jourDe(local: string): string {
  return local.substring(0, 10);
}

/** Jour civil ISO en toutes lettres : « mardi 8 décembre 2026 ». */
export function jourLisible(jour: string): string {
  return FORMAT_JOUR.format(new Date(`${jour}T00:00:00Z`));
}

/** Jour civil ISO abrégé : « mar. 8 déc. 2026 ». */
export function jourCourt(jour: string): string {
  return FORMAT_JOUR_COURT.format(new Date(`${jour}T00:00:00Z`));
}

/** Décale un jour civil ISO d'un nombre de jours, sans dépendre du fuseau du navigateur. */
export function decalerJour(jour: string, nombre: number): string {
  const date = new Date(`${jour}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + nombre);
  return date.toISOString().substring(0, 10);
}

/** Jour civil du cabinet (Paris) à l'instant donné. */
export function jourDuCabinet(reference: Date = new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Paris' }).format(reference);
}

/** Durée lisible : « 45 min », « 1 h », « 1 h 30 ». */
export function dureeLisible(minutes: number): string {
  const heures = Math.floor(minutes / 60);
  const reste = minutes % 60;
  if (heures === 0) {
    return `${reste} min`;
  }
  return reste === 0 ? `${heures} h` : `${heures} h ${String(reste).padStart(2, '0')}`;
}

/** Un rendez-vous annulé ou manqué ne compte plus dans la journée. */
export function libereLeCreneau(statut: StatutRendezVous): boolean {
  return statut === 'ANNULE' || statut === 'ABSENT';
}
