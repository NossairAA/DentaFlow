import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export type PeriodeTarif = 'PASSE' | 'EN_VIGUEUR' | 'A_VENIR';

export const LIBELLES_PERIODES: Readonly<Record<PeriodeTarif, string>> = {
  PASSE: 'Passé',
  EN_VIGUEUR: 'En vigueur',
  A_VENIR: 'À venir',
};

/** Tarif d'un acte. Les bornes de validité sont incluses, une fin absente signifie « sans fin ». */
export interface Tarif {
  readonly id: string;
  readonly montant: number;
  readonly baseRemboursement: number;
  readonly debutValidite: string;
  readonly finValidite: string | null;
  readonly periode: PeriodeTarif;
}

export interface ActeCatalogue {
  readonly id: string;
  readonly code: string;
  readonly libelle: string;
  readonly porteSurDent: boolean;
  readonly invasif: boolean;
  readonly actif: boolean;
  readonly version: number;
  readonly tarifEnVigueur: Tarif | null;
  /** Du plus ancien au plus récent. */
  readonly tarifs: readonly Tarif[];
}

export interface SaisieTarif {
  readonly montant: number;
  readonly baseRemboursement: number;
  readonly debutValidite: string;
}

export interface SaisieActe {
  readonly libelle: string;
  readonly porteSurDent: boolean;
  readonly invasif: boolean;
}

const URL_ACTES = '/api/v1/catalogue/actes';

/** Catalogue des actes : lu par tous les rôles, géré par l'administrateur. */
@Injectable({ providedIn: 'root' })
export class CatalogueService {
  private readonly http = inject(HttpClient);

  actes(): Observable<ActeCatalogue[]> {
    return this.http.get<ActeCatalogue[]>(URL_ACTES);
  }

  creer(code: string, acte: SaisieActe, tarif: SaisieTarif): Observable<ActeCatalogue> {
    return this.http.post<ActeCatalogue>(URL_ACTES, { code, ...acte, tarif });
  }

  modifier(acte: ActeCatalogue, saisie: SaisieActe, actif: boolean): Observable<ActeCatalogue> {
    return this.http.put<ActeCatalogue>(`${URL_ACTES}/${acte.id}`, {
      ...saisie,
      actif,
      version: acte.version,
    });
  }

  ajouterTarif(acte: ActeCatalogue, tarif: SaisieTarif): Observable<ActeCatalogue> {
    return this.http.post<ActeCatalogue>(`${URL_ACTES}/${acte.id}/tarifs`, {
      ...tarif,
      version: acte.version,
    });
  }

  retirerTarif(acte: ActeCatalogue, tarif: Tarif): Observable<ActeCatalogue> {
    const params = new HttpParams().set('version', acte.version);
    return this.http.delete<ActeCatalogue>(`${URL_ACTES}/${acte.id}/tarifs/${tarif.id}`, {
      params,
    });
  }
}

const FORMAT_EUROS = new Intl.NumberFormat('fr-FR', { style: 'currency', currency: 'EUR' });

/** Montant en euros au format français, par exemple « 1 100,00 € ». */
export function euros(montant: number): string {
  return FORMAT_EUROS.format(montant);
}

/** Date AAAA-MM-JJ au format JJ/MM/AAAA, sans passer par le fuseau du navigateur. */
export function dateCourte(date: string): string {
  const [annee, mois, jour] = date.split('-');
  return `${jour}/${mois}/${annee}`;
}
