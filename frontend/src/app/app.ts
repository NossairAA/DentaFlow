import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { catchError, filter, map, of } from 'rxjs';
import {
  InformationsApplication,
  InformationsApplicationService,
} from './socle/informations-application';
import { LIBELLES_ROLES, SessionService } from './identite/session';

type EtatApi =
  | { readonly statut: 'chargement' }
  | { readonly statut: 'disponible'; readonly informations: InformationsApplication }
  | { readonly statut: 'indisponible' };

const TITRES_IGNORES = new Set(['dr', 'dr.', 'pr', 'pr.', 'm.', 'mme']);

/** Deux initiales au plus pour l'avatar, sans les titres : « Dr Claire Fictive » donne « CF ». */
export function initialesDe(nomAffiche: string): string {
  const mots = nomAffiche
    .split(/\s+/)
    .filter((mot) => mot !== '' && !TITRES_IGNORES.has(mot.toLowerCase()));
  const retenus = mots.length > 1 ? [mots[0], mots[mots.length - 1]] : mots;
  return retenus.map((mot) => mot.charAt(0).toUpperCase()).join('');
}

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
})
export class App {
  private readonly informationsApplication = inject(InformationsApplicationService);
  private readonly session = inject(SessionService);
  private readonly router = inject(Router);

  protected readonly utilisateur = this.session.utilisateur;
  protected readonly mfaAConfigurer = this.session.mfaAConfigurer;
  protected readonly libelleRole = computed(() => {
    const utilisateur = this.utilisateur();
    return utilisateur ? LIBELLES_ROLES[utilisateur.role] : '';
  });
  protected readonly initiales = computed(() => initialesDe(this.utilisateur()?.nomAffiche ?? ''));
  /** Menu de navigation déplié, sur petit écran seulement. */
  protected readonly menuOuvert = signal(false);

  protected readonly etatApi = toSignal(
    this.informationsApplication.lire().pipe(
      map((informations): EtatApi => ({ statut: 'disponible', informations })),
      catchError(() => of<EtatApi>({ statut: 'indisponible' })),
    ),
    { initialValue: { statut: 'chargement' } as EtatApi },
  );

  constructor() {
    this.router.events
      .pipe(
        filter((evenement) => evenement instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.menuOuvert.set(false));
  }

  protected basculerMenu(): void {
    this.menuOuvert.update((ouvert) => !ouvert);
  }

  protected async deconnecter(): Promise<void> {
    this.menuOuvert.set(false);
    await this.session.deconnecter();
    await this.router.navigateByUrl('/connexion');
  }
}
