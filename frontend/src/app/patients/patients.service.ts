import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type StatutPatient = 'ACTIF' | 'ARCHIVE';
export type TypeAntecedent = 'MEDICAL' | 'CHIRURGICAL' | 'TRAITEMENT_EN_COURS' | 'AUTRE';
export type Severite = 'LEGERE' | 'MODEREE' | 'SEVERE';
export type ObjetConsentement =
  'SOINS_CONSERVATEURS' | 'CHIRURGIE' | 'IMPLANTOLOGIE' | 'ORTHODONTIE' | 'ANESTHESIE';

export const LIBELLES_TYPES: Readonly<Record<TypeAntecedent, string>> = {
  MEDICAL: 'Médical',
  CHIRURGICAL: 'Chirurgical',
  TRAITEMENT_EN_COURS: 'Traitement en cours',
  AUTRE: 'Autre',
};

export const LIBELLES_SEVERITES: Readonly<Record<Severite, string>> = {
  LEGERE: 'Légère',
  MODEREE: 'Modérée',
  SEVERE: 'Sévère',
};

export const LIBELLES_OBJETS: Readonly<Record<ObjetConsentement, string>> = {
  SOINS_CONSERVATEURS: 'Soins conservateurs',
  CHIRURGIE: 'Chirurgie',
  IMPLANTOLOGIE: 'Implantologie',
  ORTHODONTIE: 'Orthodontie',
  ANESTHESIE: 'Anesthésie',
};

/** Ligne de recherche : identité courte, sans coordonnée ni donnée médicale. */
export interface LignePatient {
  readonly id: string;
  readonly nom: string;
  readonly prenom: string;
  readonly dateNaissance: string;
  readonly statut: StatutPatient;
}

export interface PagePatients {
  readonly elements: readonly LignePatient[];
  readonly page: number;
  readonly taille: number;
  readonly total: number;
}

/** Identité et coordonnées. Le serveur n'y met jamais de donnée médicale. */
export interface FichePatient {
  readonly id: string;
  readonly nom: string;
  readonly prenom: string;
  readonly dateNaissance: string;
  readonly telephone: string | null;
  readonly courriel: string | null;
  readonly adresse: string | null;
  readonly statut: StatutPatient;
  readonly archiveLe: string | null;
  readonly version: number;
}

export interface SaisiePatient {
  readonly nom: string;
  readonly prenom: string;
  readonly dateNaissance: string;
  readonly telephone: string | null;
  readonly courriel: string | null;
  readonly adresse: string | null;
}

export interface Retrait {
  readonly le: string;
  readonly par: string;
  readonly motif: string;
}

export interface Antecedent {
  readonly id: string;
  readonly type: TypeAntecedent;
  readonly description: string;
  readonly dateSurvenue: string | null;
  readonly saisiPar: string;
  readonly saisiLe: string;
  readonly retrait: Retrait | null;
}

export interface Allergie {
  readonly id: string;
  readonly substance: string;
  readonly severite: Severite;
  readonly saisiPar: string;
  readonly saisiLe: string;
  readonly retrait: Retrait | null;
}

export interface Consentement {
  readonly id: string;
  readonly objet: ObjetConsentement;
  readonly dateSignature: string;
  readonly recueilliPar: string;
  readonly enregistreLe: string;
  readonly revoqueLe: string | null;
  readonly revoquePar: string | null;
}

/** Dossier médical, réservé au dentiste et à l'assistant. */
export interface DossierMedical {
  readonly antecedents: readonly Antecedent[];
  readonly allergies: readonly Allergie[];
  readonly consentements: readonly Consentement[];
}

const URL_PATIENTS = '/api/v1/patients';

/** Chaque appel est journalisé par le serveur, lectures comprises. */
@Injectable({ providedIn: 'root' })
export class PatientsService {
  private readonly http = inject(HttpClient);

  rechercher(
    recherche: string,
    inclureArchives: boolean,
    page: number,
    taille: number,
  ): Observable<PagePatients> {
    let parametres = new HttpParams()
      .set('page', page)
      .set('taille', taille)
      .set('inclureArchives', inclureArchives);
    if (recherche.trim().length > 0) {
      parametres = parametres.set('recherche', recherche.trim());
    }
    return this.http.get<PagePatients>(URL_PATIENTS, { params: parametres });
  }

  creer(saisie: SaisiePatient): Observable<FichePatient> {
    return this.http.post<FichePatient>(URL_PATIENTS, saisie);
  }

  consulter(id: string): Observable<FichePatient> {
    return this.http.get<FichePatient>(`${URL_PATIENTS}/${id}`);
  }

  modifier(id: string, saisie: SaisiePatient, version: number): Observable<FichePatient> {
    return this.http.put<FichePatient>(`${URL_PATIENTS}/${id}`, { ...saisie, version });
  }

  archiver(id: string): Observable<FichePatient> {
    return this.http.post<FichePatient>(`${URL_PATIENTS}/${id}/archivage`, null);
  }

  dossierMedical(id: string): Observable<DossierMedical> {
    return this.http.get<DossierMedical>(`${URL_PATIENTS}/${id}/dossier-medical`);
  }

  ajouterAntecedent(
    id: string,
    type: TypeAntecedent,
    description: string,
    dateSurvenue: string | null,
  ): Observable<Antecedent> {
    return this.http.post<Antecedent>(`${URL_PATIENTS}/${id}/antecedents`, {
      type,
      description,
      dateSurvenue,
    });
  }

  retirerAntecedent(id: string, antecedentId: string, motif: string): Observable<Antecedent> {
    return this.http.post<Antecedent>(`${URL_PATIENTS}/${id}/antecedents/${antecedentId}/retrait`, {
      motif,
    });
  }

  ajouterAllergie(id: string, substance: string, severite: Severite): Observable<Allergie> {
    return this.http.post<Allergie>(`${URL_PATIENTS}/${id}/allergies`, { substance, severite });
  }

  retirerAllergie(id: string, allergieId: string, motif: string): Observable<Allergie> {
    return this.http.post<Allergie>(`${URL_PATIENTS}/${id}/allergies/${allergieId}/retrait`, {
      motif,
    });
  }

  enregistrerConsentement(
    id: string,
    objet: ObjetConsentement,
    dateSignature: string,
  ): Observable<Consentement> {
    return this.http.post<Consentement>(`${URL_PATIENTS}/${id}/consentements`, {
      objet,
      dateSignature,
    });
  }

  revoquerConsentement(id: string, consentementId: string): Observable<Consentement> {
    return this.http.post<Consentement>(
      `${URL_PATIENTS}/${id}/consentements/${consentementId}/revocation`,
      null,
    );
  }
}

const FORMAT_DATE = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'long', timeZone: 'UTC' });
const FORMAT_INSTANT = new Intl.DateTimeFormat('fr-FR', {
  dateStyle: 'short',
  timeStyle: 'short',
  timeZone: 'Europe/Paris',
});

/** Date civile ISO (AAAA-MM-JJ) en toutes lettres, sans décalage de fuseau. */
export function dateLisible(date: string | null): string {
  return date ? FORMAT_DATE.format(new Date(`${date}T00:00:00Z`)) : '';
}

/** Instant ISO à l'heure de Paris. */
export function instantLisible(instant: string | null): string {
  return instant ? FORMAT_INSTANT.format(new Date(instant)) : '';
}

/** Saisie facultative : une chaîne vide devient null. */
export function facultatif(valeur: string): string | null {
  const nettoyee = valeur.trim();
  return nettoyee.length > 0 ? nettoyee : null;
}

/** Âge en années révolues à la date de référence, à partir d'une date civile ISO. */
export function ageEnAnnees(dateNaissance: string, reference: Date = new Date()): number {
  const [annee, mois, jour] = dateNaissance.split('-').map(Number);
  let age = reference.getFullYear() - annee!;
  const moisReference = reference.getMonth() + 1;
  if (moisReference < mois! || (moisReference === mois! && reference.getDate() < jour!)) {
    age -= 1;
  }
  return Math.max(0, age);
}

/** Date de naissance lisible suivie de l'âge : « 14 mars 1988, 38 ans ». */
export function naissanceEtAge(dateNaissance: string, reference: Date = new Date()): string {
  const age = ageEnAnnees(dateNaissance, reference);
  return `${dateLisible(dateNaissance)}, ${age} an${age > 1 ? 's' : ''}`;
}

/** Initiales du prénom puis du nom, pour l'avatar du dossier. */
export function initialesPatient(prenom: string, nom: string): string {
  return `${prenom.trim().charAt(0)}${nom.trim().charAt(0)}`.toUpperCase();
}
