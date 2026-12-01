import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Role } from '../identite/session';

/** Compte vu par l'administrateur. Aucune donnée d'authentification. */
export interface Compte {
  readonly id: string;
  readonly identifiant: string;
  readonly nomAffiche: string;
  readonly role: Role;
  readonly actif: boolean;
  readonly verrouille: boolean;
  readonly motDePasseProvisoire: boolean;
  readonly mfaActive: boolean;
  readonly creeLe: string;
}

export interface PageComptes {
  readonly elements: readonly Compte[];
  readonly page: number;
  readonly taille: number;
  readonly total: number;
}

export interface NouveauCompte {
  readonly identifiant: string;
  readonly nomAffiche: string;
  readonly role: Role;
  readonly motDePasseProvisoire: string;
}

const URL_COMPTES = '/api/v1/comptes';

@Injectable({ providedIn: 'root' })
export class ComptesService {
  private readonly http = inject(HttpClient);

  lister(page: number, taille: number): Observable<PageComptes> {
    const parametres = new HttpParams().set('page', page).set('taille', taille);
    return this.http.get<PageComptes>(URL_COMPTES, { params: parametres });
  }

  creer(compte: NouveauCompte): Observable<Compte> {
    return this.http.post<Compte>(URL_COMPTES, compte);
  }

  changerRole(id: string, role: Role): Observable<Compte> {
    return this.http.put<Compte>(`${URL_COMPTES}/${id}/role`, { role });
  }

  desactiver(id: string): Observable<Compte> {
    return this.http.post<Compte>(`${URL_COMPTES}/${id}/desactivation`, null);
  }

  reactiver(id: string): Observable<Compte> {
    return this.http.post<Compte>(`${URL_COMPTES}/${id}/reactivation`, null);
  }

  deverrouiller(id: string): Observable<Compte> {
    return this.http.post<Compte>(`${URL_COMPTES}/${id}/deverrouillage`, null);
  }

  /** Retire la double authentification, par exemple après la perte du téléphone. */
  reinitialiserDoubleAuthentification(id: string): Observable<Compte> {
    return this.http.post<Compte>(`${URL_COMPTES}/${id}/reinitialisation-mfa`, null);
  }

  reinitialiserMotDePasse(id: string, motDePasseProvisoire: string): Observable<Compte> {
    return this.http.put<Compte>(`${URL_COMPTES}/${id}/mot-de-passe-provisoire`, {
      motDePasseProvisoire,
    });
  }
}
