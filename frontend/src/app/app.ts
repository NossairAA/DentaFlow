import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterOutlet } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import {
  InformationsApplication,
  InformationsApplicationService,
} from './socle/informations-application';

type EtatApi =
  | { readonly statut: 'chargement' }
  | { readonly statut: 'disponible'; readonly informations: InformationsApplication }
  | { readonly statut: 'indisponible' };

@Component({
  selector: 'app-root',
  imports: [RouterOutlet],
  templateUrl: './app.html',
})
export class App {
  private readonly informationsApplication = inject(InformationsApplicationService);

  protected readonly etatApi = toSignal(
    this.informationsApplication.lire().pipe(
      map((informations): EtatApi => ({ statut: 'disponible', informations })),
      catchError(() => of<EtatApi>({ statut: 'indisponible' })),
    ),
    { initialValue: { statut: 'chargement' } as EtatApi },
  );
}
