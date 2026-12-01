import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Entrée du journal d'audit, vue par l'administrateur. */
export interface EntreeAudit {
  readonly numero: number;
  readonly horodatage: string;
  readonly utilisateurId: string | null;
  readonly nomAffiche: string | null;
  readonly role: string | null;
  readonly action: string;
  readonly typeRessource: string | null;
  readonly ressourceId: string | null;
  readonly patientId: string | null;
  readonly resultat: 'SUCCES' | 'ECHEC';
  readonly motif: string | null;
  readonly adresseIp: string | null;
  readonly empreinte: string;
}

export interface PageJournal {
  readonly elements: readonly EntreeAudit[];
  readonly page: number;
  readonly taille: number;
  readonly total: number;
}

export type Anomalie = 'NUMERO_INATTENDU' | 'CHAINAGE_ROMPU' | 'CONTENU_ALTERE';

/** Résultat d'une vérification de la chaîne d'empreintes. */
export interface VerificationChaine {
  readonly integre: boolean;
  readonly entreesVerifiees: number;
  readonly numeroEnDefaut: number | null;
  readonly anomalie: Anomalie | null;
  readonly verifieeLe: string;
}

const URL_AUDIT = '/api/v1/audit';

@Injectable({ providedIn: 'root' })
export class JournalService {
  private readonly http = inject(HttpClient);

  lister(page: number, taille: number): Observable<PageJournal> {
    const parametres = new HttpParams().set('page', page).set('taille', taille);
    return this.http.get<PageJournal>(`${URL_AUDIT}/entrees`, { params: parametres });
  }

  verifier(): Observable<VerificationChaine> {
    return this.http.get<VerificationChaine>(`${URL_AUDIT}/verification`);
  }
}
