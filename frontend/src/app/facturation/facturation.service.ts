import { HttpClient, HttpHeaders, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

export type EtatReglement = 'EMISE' | 'PARTIELLEMENT_PAYEE' | 'SOLDEE';
export type ModePaiement = 'CARTE' | 'ESPECES' | 'CHEQUE' | 'VIREMENT';

export const LIBELLES_ETATS: Readonly<Record<EtatReglement, string>> = {
  EMISE: 'À régler',
  PARTIELLEMENT_PAYEE: 'Partiellement payée',
  SOLDEE: 'Soldée',
};

export const LIBELLES_MODES: Readonly<Record<ModePaiement, string>> = {
  CARTE: 'Carte bancaire',
  ESPECES: 'Espèces',
  CHEQUE: 'Chèque',
  VIREMENT: 'Virement',
};

export const MODES_PAIEMENT: readonly ModePaiement[] = ['CARTE', 'ESPECES', 'CHEQUE', 'VIREMENT'];

/** Facture d'une liste. Le reste dû et l'état sont calculés par le serveur. */
export interface ResumeFacture {
  readonly id: string;
  readonly numero: string;
  readonly patientId: string;
  readonly patientNom: string;
  readonly patientPrenom: string;
  readonly praticienNom: string;
  readonly rendezVousId: string;
  readonly dateSoin: string;
  readonly emiseLe: string;
  readonly montantTotal: number;
  readonly partPatient: number;
  readonly resteDu: number;
  readonly etat: EtatReglement;
}

export interface PageFactures {
  readonly elements: readonly ResumeFacture[];
  readonly page: number;
  readonly taille: number;
  readonly total: number;
}

export interface LigneFacture {
  readonly code: string;
  readonly libelle: string;
  readonly numeroDent: number | null;
  readonly dateActe: string;
  readonly montant: number;
  readonly baseRemboursement: number;
  readonly partPriseEnCharge: number;
}

export interface Paiement {
  readonly id: string;
  readonly montant: number;
  readonly mode: ModePaiement;
  readonly auteurNom: string;
  readonly recuLe: string;
}

export interface Avoir {
  readonly id: string;
  readonly numero: string;
  readonly montant: number;
  readonly motif: string;
  readonly auteurNom: string;
  readonly emisLe: string;
}

/** Autre facture du même rendez-vous, citée par son numéro. */
export interface ReferenceFacture {
  readonly id: string;
  readonly numero: string;
}

/** Facture complète, immuable. Seuls les paiements, les avoirs et le reste dû évoluent. */
export interface Facture extends ResumeFacture {
  /** Facture initiale, pour une facture complémentaire (ADR-0021). */
  readonly factureOrigine?: ReferenceFacture | null;
  /** Factures complémentaires d'une facture initiale. */
  readonly complements?: readonly ReferenceFacture[];
  readonly tauxPriseEnCharge: number;
  readonly partPriseEnCharge: number;
  readonly totalPaiements: number;
  readonly totalAvoirs: number;
  readonly lignes: readonly LigneFacture[];
  readonly paiements: readonly Paiement[];
  readonly avoirs: readonly Avoir[];
}

const URL_FACTURES = '/api/v1/factures';

/** Factures, paiements et avoirs, pour le dentiste et le secrétariat. */
@Injectable({ providedIn: 'root' })
export class FacturationService {
  private readonly http = inject(HttpClient);

  rechercher(
    recherche: string,
    aRegler: boolean,
    page: number,
    taille: number,
  ): Observable<PageFactures> {
    let params = new HttpParams().set('aRegler', aRegler).set('page', page).set('taille', taille);
    if (recherche) {
      params = params.set('recherche', recherche);
    }
    return this.http.get<PageFactures>(URL_FACTURES, { params });
  }

  facture(id: string): Observable<Facture> {
    return this.http.get<Facture>(`${URL_FACTURES}/${id}`);
  }

  duPatient(patientId: string): Observable<ResumeFacture[]> {
    return this.http.get<ResumeFacture[]>(`/api/v1/patients/${patientId}/factures`);
  }

  /** Facture du rendez-vous, `null` tant qu'elle n'est pas émise ou s'il n'y a pas eu d'acte. */
  duRendezVous(rendezVousId: string): Observable<ResumeFacture | null> {
    return this.http
      .get<ResumeFacture>(`/api/v1/rendez-vous/${rendezVousId}/facture`, { observe: 'response' })
      .pipe(map((reponse: HttpResponse<ResumeFacture>) => reponse.body));
  }

  /**
   * Enregistre un paiement. La clé d'idempotence est créée une fois par saisie et renvoyée telle
   * quelle en cas de nouvel essai : le serveur ne crée jamais deux paiements pour une même clé.
   */
  encaisser(
    facture: string,
    montant: number,
    mode: ModePaiement,
    cle: string,
  ): Observable<Facture> {
    return this.http.post<Facture>(
      `${URL_FACTURES}/${facture}/paiements`,
      { montant, mode },
      { headers: new HttpHeaders({ 'Idempotency-Key': cle }) },
    );
  }

  emettreAvoir(facture: string, montant: number, motif: string): Observable<Facture> {
    return this.http.post<Facture>(`${URL_FACTURES}/${facture}/avoirs`, { montant, motif });
  }
}

/** Nouvelle clé d'idempotence pour une saisie de paiement. */
export function nouvelleCle(): string {
  return crypto.randomUUID();
}

/** Montant saisi en euros, avec une virgule ou un point, converti en nombre. */
export function montantSaisi(saisie: string): number {
  return Number(saisie.trim().replace(',', '.'));
}

/** Montant à deux décimales pour un champ de saisie, par exemple « 58,97 ». */
export function montantPourSaisie(montant: number): string {
  return montant.toFixed(2).replace('.', ',');
}

/** Instant ISO au format JJ/MM/AAAA à HH:MM, à l'heure de Paris. */
export function dateHeure(instant: string): string {
  return new Intl.DateTimeFormat('fr-FR', {
    timeZone: 'Europe/Paris',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(instant));
}
