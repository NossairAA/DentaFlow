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

/** Utilisateur connecté, tel que renvoyé par GET /api/v1/session. */
export interface Utilisateur {
  readonly id: string;
  readonly identifiant: string;
  readonly nomAffiche: string;
  readonly role: Role;
  readonly motDePasseProvisoire: boolean;
}

interface EtatSession {
  readonly authentifie: boolean;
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

  readonly utilisateur = this.courant.asReadonly();
  readonly connecte = computed(() => this.courant() !== null);

  /** Lit l'état de la session. Dépose aussi le cookie CSRF nécessaire à la connexion. */
  async charger(): Promise<void> {
    try {
      const etat = await firstValueFrom(this.http.get<EtatSession>(URL_SESSION));
      this.courant.set(etat.utilisateur);
    } catch {
      this.courant.set(null);
    }
  }

  async connecter(identifiant: string, motDePasse: string): Promise<Utilisateur> {
    const etat = await firstValueFrom(
      this.http.post<EtatSession>(URL_SESSION, { identifiant, motDePasse }),
    );
    if (!etat.utilisateur) {
      throw new Error('Réponse de connexion sans utilisateur');
    }
    this.courant.set(etat.utilisateur);
    return etat.utilisateur;
  }

  async changerMotDePasse(motDePasseActuel: string, nouveauMotDePasse: string): Promise<void> {
    const etat = await firstValueFrom(
      this.http.put<EtatSession>(`${URL_SESSION}/mot-de-passe`, {
        motDePasseActuel,
        nouveauMotDePasse,
      }),
    );
    this.courant.set(etat.utilisateur);
  }

  /** Ferme la session côté serveur, puis récupère un nouveau jeton CSRF. */
  async deconnecter(): Promise<void> {
    try {
      await firstValueFrom(this.http.delete<void>(URL_SESSION));
    } finally {
      this.courant.set(null);
      await this.charger();
    }
  }

  /** Oublie l'utilisateur quand le serveur a fermé la session. */
  oublier(): void {
    this.courant.set(null);
  }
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
