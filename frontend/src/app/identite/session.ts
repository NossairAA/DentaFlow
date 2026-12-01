import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export type Role = 'DENTISTE' | 'ASSISTANT' | 'SECRETAIRE' | 'ADMIN';

export const LIBELLES_ROLES: Readonly<Record<Role, string>> = {
  DENTISTE: 'Dentiste',
  ASSISTANT: 'Assistant dentaire',
  SECRETAIRE: 'Secrétaire',
  ADMIN: 'Administrateur',
};

/**
 * Étape de la connexion. MFA_A_VERIFIER : mot de passe correct, code attendu, aucune donnée du
 * compte. Les deux suivantes limitent l'accès à leur page. COMPLETE : accès selon le rôle.
 */
export type EtapeConnexion =
  'MFA_A_VERIFIER' | 'MOT_DE_PASSE_A_CHANGER' | 'MFA_A_CONFIGURER' | 'COMPLETE';

/** Utilisateur connecté, tel que renvoyé par GET /api/v1/session. */
export interface Utilisateur {
  readonly id: string;
  readonly identifiant: string;
  readonly nomAffiche: string;
  readonly role: Role;
  readonly motDePasseProvisoire: boolean;
  readonly mfaActive: boolean;
}

export interface EtatSession {
  readonly authentifie: boolean;
  readonly etape: EtapeConnexion | null;
  readonly utilisateur: Utilisateur | null;
}

const URL_SESSION = '/api/v1/session';

/**
 * Session de l'utilisateur. La session vit côté serveur, dans un cookie HttpOnly : le front ne
 * stocke aucun jeton. Le jeton CSRF est lu dans le cookie XSRF-TOKEN par HttpClient.
 */
@Injectable({ providedIn: 'root' })
export class SessionService {
  private readonly http = inject(HttpClient);
  private readonly courant = signal<Utilisateur | null>(null);
  private readonly etapeCourante = signal<EtapeConnexion | null>(null);

  readonly utilisateur = this.courant.asReadonly();
  readonly etape = this.etapeCourante.asReadonly();
  readonly connecte = computed(() => this.courant() !== null);
  /** Le rôle impose la double authentification et elle n'est pas encore active. */
  readonly mfaAConfigurer = computed(() => this.etapeCourante() === 'MFA_A_CONFIGURER');

  /** Lit l'état de la session. Dépose aussi le cookie CSRF nécessaire à la connexion. */
  async charger(): Promise<void> {
    try {
      this.appliquer(await firstValueFrom(this.http.get<EtatSession>(URL_SESSION)));
    } catch {
      this.oublier();
    }
  }

  /**
   * Premier facteur. Sur un compte à double authentification, l'état renvoyé attend le code
   * (étape MFA_A_VERIFIER) et ne contient aucun utilisateur.
   */
  async connecter(identifiant: string, motDePasse: string): Promise<EtatSession> {
    const etat = await firstValueFrom(
      this.http.post<EtatSession>(URL_SESSION, { identifiant, motDePasse }),
    );
    this.appliquer(etat);
    return etat;
  }

  /** Second facteur : code de l'application d'authentification ou code de secours. */
  async verifierCode(code: string): Promise<EtatSession> {
    const etat = await firstValueFrom(
      this.http.post<EtatSession>(`${URL_SESSION}/verification-mfa`, { code }),
    );
    this.appliquer(etat);
    return etat;
  }

  /** Met à jour la session après une réponse du serveur qui la renouvelle. */
  appliquer(etat: EtatSession): void {
    this.courant.set(etat.utilisateur ?? null);
    this.etapeCourante.set(etat.etape ?? null);
  }

  async changerMotDePasse(motDePasseActuel: string, nouveauMotDePasse: string): Promise<void> {
    const etat = await firstValueFrom(
      this.http.put<EtatSession>(`${URL_SESSION}/mot-de-passe`, {
        motDePasseActuel,
        nouveauMotDePasse,
      }),
    );
    this.appliquer(etat);
  }

  /** Ferme la session côté serveur, puis récupère un nouveau jeton CSRF. */
  async deconnecter(): Promise<void> {
    try {
      await firstValueFrom(this.http.delete<void>(URL_SESSION));
    } finally {
      this.oublier();
      await this.charger();
    }
  }

  /** Oublie l'utilisateur quand le serveur a fermé la session. */
  oublier(): void {
    this.courant.set(null);
    this.etapeCourante.set(null);
  }
}

/** Code stable d'une erreur d'API au format ProblemDetail, ou null. */
export function codeErreur(erreur: unknown): string | null {
  if (erreur instanceof HttpErrorResponse) {
    const code = (erreur.error as { code?: unknown } | null)?.code;
    return typeof code === 'string' ? code : null;
  }
  return null;
}

/** Message lisible d'une erreur d'API au format ProblemDetail, sans détail technique. */
export function messageErreur(erreur: unknown, parDefaut: string): string {
  if (erreur instanceof HttpErrorResponse && erreur.status > 0 && erreur.status < 500) {
    const detail = (erreur.error as { detail?: unknown } | null)?.detail;
    if (typeof detail === 'string' && detail.length > 0) {
      return detail;
    }
  }
  return parDefaut;
}
