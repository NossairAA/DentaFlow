import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type EtatDentaire =
  | 'SAINE'
  | 'CARIEE'
  | 'OBTUREE'
  | 'DEVITALISEE'
  | 'COURONNEE'
  | 'FRACTUREE'
  | 'ABSENTE'
  | 'IMPLANT';

export const LIBELLES_ETATS: Readonly<Record<EtatDentaire, string>> = {
  SAINE: 'Saine',
  CARIEE: 'Cariée',
  OBTUREE: 'Obturée',
  DEVITALISEE: 'Dévitalisée',
  COURONNEE: 'Couronnée',
  FRACTUREE: 'Fracturée',
  ABSENTE: 'Absente',
  IMPLANT: 'Implant',
};

/** Abréviation affichée dans la dent : l'état ne se lit jamais à la seule couleur. */
export const ABREVIATIONS_ETATS: Readonly<Record<EtatDentaire, string>> = {
  SAINE: 'S',
  CARIEE: 'Ca',
  OBTUREE: 'Ob',
  DEVITALISEE: 'Dv',
  COURONNEE: 'Co',
  FRACTUREE: 'Fr',
  ABSENTE: 'Ab',
  IMPLANT: 'Im',
};

export type StatutConstat = 'A_VALIDER' | 'VALIDE' | 'REJETE';

export const LIBELLES_STATUTS_CONSTAT: Readonly<Record<StatutConstat, string>> = {
  A_VALIDER: 'À valider',
  VALIDE: 'Validé',
  REJETE: 'Rejeté',
};

export type Face = 'M' | 'O' | 'D' | 'V' | 'L';

export const LIBELLES_FACES: Readonly<Record<Face, string>> = {
  M: 'Mésiale',
  O: 'Occlusale',
  D: 'Distale',
  V: 'Vestibulaire',
  L: 'Linguale',
};

export interface Constat {
  readonly id: string;
  readonly numeroDent: number;
  readonly etat: EtatDentaire;
  readonly commentaire: string | null;
  readonly statut: StatutConstat;
  readonly auteurNom: string;
  readonly saisiLe: string;
  readonly traiteParNom: string | null;
  readonly traiteLe: string | null;
  readonly motifRejet: string | null;
}

export interface ActeRealise {
  readonly id: string;
  readonly nature: 'REALISE' | 'ANNULATION';
  readonly rendezVousId: string;
  readonly numeroDent: number | null;
  readonly faces: string | null;
  readonly code: string;
  readonly libelle: string;
  readonly invasif: boolean;
  readonly montant: number;
  readonly baseRemboursement: number;
  readonly dateActe: string;
  readonly acteAnnuleId: string | null;
  readonly motifAnnulation: string | null;
  /** Motif d'un acte oublié, ajouté après la fin du rendez-vous (ADR-0021). */
  readonly motifAjout?: string | null;
  readonly auteurId: string;
  readonly auteurNom: string;
  readonly enregistreLe: string;
  /** Vrai pour un acte réalisé qu'une annulation neutralise. */
  readonly annule: boolean;
}

/** Rendez-vous EN_COURS du patient, le seul où des actes s'enregistrent. */
export interface SeanceEnCours {
  readonly rendezVousId: string;
  readonly nomPraticien: string;
  readonly debut: string;
  /** Vrai si l'utilisateur connecté est le praticien du rendez-vous. */
  readonly praticienConnecte: boolean;
}

export interface SchemaDentaire {
  readonly patient: {
    readonly nom: string;
    readonly prenom: string;
    readonly dateNaissance: string;
  };
  readonly archive: boolean;
  /** Dents qui ont au moins un constat validé, avec leur état courant. */
  readonly dents: readonly { readonly numero: number; readonly etat: EtatDentaire }[];
  /** Du plus récent au plus ancien. */
  readonly constats: readonly Constat[];
  /** Actes et annulations, du plus récent au plus ancien. */
  readonly actes: readonly ActeRealise[];
  readonly seanceEnCours: SeanceEnCours | null;
}

export interface SaisieActe {
  readonly rendezVousId: string;
  readonly code: string;
  readonly numeroDent: number | null;
  readonly faces: readonly Face[];
}

const URL_PATIENTS = '/api/v1/patients';

/** Schéma dentaire et actes. Chaque appel est journalisé par le serveur, lectures comprises. */
@Injectable({ providedIn: 'root' })
export class SchemaDentaireService {
  private readonly http = inject(HttpClient);

  schema(patientId: string): Observable<SchemaDentaire> {
    return this.http.get<SchemaDentaire>(`${URL_PATIENTS}/${patientId}/schema-dentaire`);
  }

  saisirConstat(
    patientId: string,
    numeroDent: number,
    etat: EtatDentaire,
    commentaire: string,
  ): Observable<Constat> {
    return this.http.post<Constat>(`${URL_PATIENTS}/${patientId}/constats`, {
      numeroDent,
      etat,
      commentaire: commentaire.trim() || null,
    });
  }

  validerConstat(patientId: string, constatId: string): Observable<Constat> {
    return this.http.post<Constat>(
      `${URL_PATIENTS}/${patientId}/constats/${constatId}/validation`,
      {},
    );
  }

  rejeterConstat(patientId: string, constatId: string, motif: string): Observable<Constat> {
    return this.http.post<Constat>(`${URL_PATIENTS}/${patientId}/constats/${constatId}/rejet`, {
      motif,
    });
  }

  enregistrerActe(patientId: string, acte: SaisieActe): Observable<ActeRealise> {
    return this.http.post<ActeRealise>(`${URL_PATIENTS}/${patientId}/actes`, acte);
  }

  annulerActe(patientId: string, acteId: string, motif: string): Observable<ActeRealise> {
    return this.http.post<ActeRealise>(`${URL_PATIENTS}/${patientId}/actes/${acteId}/annulation`, {
      motif,
    });
  }
}

/**
 * Arcades en notation FDI, telles que le praticien les voit face au patient : la droite du patient
 * à gauche de l'écran. Haut : quadrants 1 puis 2. Bas : quadrants 4 puis 3.
 */
export interface Arcades {
  readonly haut: readonly number[];
  readonly bas: readonly number[];
}

function quadrant(numero: number, nombre: number, versLeMilieu: boolean): number[] {
  const positions = Array.from({ length: nombre }, (_, indice) => indice + 1);
  const ordonnees = versLeMilieu ? positions.reverse() : positions;
  return ordonnees.map((position) => numero * 10 + position);
}

export const DENTURE_PERMANENTE: Arcades = {
  haut: [...quadrant(1, 8, true), ...quadrant(2, 8, false)],
  bas: [...quadrant(4, 8, true), ...quadrant(3, 8, false)],
};

export const DENTURE_TEMPORAIRE: Arcades = {
  haut: [...quadrant(5, 5, true), ...quadrant(6, 5, false)],
  bas: [...quadrant(8, 5, true), ...quadrant(7, 5, false)],
};

/** Nom usuel d'une dent, par exemple « 36 : première molaire inférieure gauche ». */
export function nomDent(numero: number): string {
  const quadrantDent = Math.floor(numero / 10);
  const position = numero % 10;
  const temporaire = quadrantDent >= 5;
  const noms = temporaire
    ? ['incisive centrale', 'incisive latérale', 'canine', 'première molaire', 'deuxième molaire']
    : [
        'incisive centrale',
        'incisive latérale',
        'canine',
        'première prémolaire',
        'deuxième prémolaire',
        'première molaire',
        'deuxième molaire',
        'troisième molaire',
      ];
  const arcade = [1, 2, 5, 6].includes(quadrantDent) ? 'supérieure' : 'inférieure';
  const cote = [1, 4, 5, 8].includes(quadrantDent) ? 'droite' : 'gauche';
  const lactee = temporaire ? ' temporaire' : '';
  return `${numero} : ${noms[position - 1]}${lactee} ${arcade} ${cote}`;
}
