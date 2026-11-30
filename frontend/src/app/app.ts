import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import {
  InformationsApplication,
  InformationsApplicationService,
} from './socle/informations-application';
import { LIBELLES_ROLES, SessionService } from './identite/session';

type EtatApi =
  | { readonly statut: 'chargement' }
  | { readonly statut: 'disponible'; readonly informations: InformationsApplication }
  | { readonly statut: 'indisponible' };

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
  protected readonly libelleRole = computed(() => {
    const utilisateur = this.utilisateur();
    return utilisateur ? LIBELLES_ROLES[utilisateur.role] : '';
  });

  protected readonly etatApi = toSignal(
    this.informationsApplication.lire().pipe(
      map((informations): EtatApi => ({ statut: 'disponible', informations })),
      catchError(() => of<EtatApi>({ statut: 'indisponible' })),
    ),
    { initialValue: { statut: 'chargement' } as EtatApi },
  );

  protected async deconnecter(): Promise<void> {
    await this.session.deconnecter();
    await this.router.navigateByUrl('/connexion');
  }
}
