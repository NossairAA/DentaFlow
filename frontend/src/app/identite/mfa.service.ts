import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { EtatSession, SessionService } from './session';

export interface EtatMfa {
  readonly active: boolean;
  readonly obligatoire: boolean;
  readonly codesSecoursRestants: number;
}

/** Secret proposé à l'enrôlement : à scanner en QR code ou à saisir à la main. */
export interface PropositionMfa {
  readonly secret: string;
  readonly uri: string;
  readonly qrCode: string;
}

interface ActivationMfa {
  readonly session: EtatSession;
  readonly codesSecours: readonly string[];
}

interface CodesSecours {
  readonly codesSecours: readonly string[];
}

const URL_MFA = '/api/v1/mfa';

/**
 * Double authentification du titulaire de la session. Le secret proposé reste côté serveur, dans
 * la session : le front ne l'affiche que pour l'enrôlement et ne le stocke jamais.
 */
@Injectable({ providedIn: 'root' })
export class MfaService {
  private readonly http = inject(HttpClient);
  private readonly session = inject(SessionService);

  etat(): Promise<EtatMfa> {
    return firstValueFrom(this.http.get<EtatMfa>(URL_MFA));
  }

  proposer(): Promise<PropositionMfa> {
    return firstValueFrom(this.http.post<PropositionMfa>(`${URL_MFA}/enrolement`, null));
  }

  /** Confirme l'enrôlement. Renvoie les codes de secours, montrés une seule fois. */
  async activer(code: string): Promise<readonly string[]> {
    const activation = await firstValueFrom(
      this.http.post<ActivationMfa>(`${URL_MFA}/activation`, { code }),
    );
    this.session.appliquer(activation.session);
    return activation.codesSecours;
  }

  async desactiver(code: string): Promise<void> {
    this.session.appliquer(
      await firstValueFrom(this.http.post<EtatSession>(`${URL_MFA}/desactivation`, { code })),
    );
  }

  async regenererCodesDeSecours(code: string): Promise<readonly string[]> {
    const resultat = await firstValueFrom(
      this.http.post<CodesSecours>(`${URL_MFA}/codes-de-secours`, { code }),
    );
    return resultat.codesSecours;
  }
}
