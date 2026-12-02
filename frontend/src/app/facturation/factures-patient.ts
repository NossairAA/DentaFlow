import { Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { dateCourte, euros } from '../catalogue/catalogue.service';
import { FacturationService, LIBELLES_ETATS, ResumeFacture } from './facturation.service';

/**
 * Factures d'un patient, de la plus récente à la plus ancienne, sur sa fiche. Réservée au dentiste et
 * au secrétariat, chargée à la demande. Chaque lecture est journalisée par le serveur.
 */
@Component({
  selector: 'app-factures-patient',
  imports: [RouterLink],
  templateUrl: './factures-patient.html',
})
export class FacturesPatient {
  private readonly facturation = inject(FacturationService);

  readonly patientId = input.required<string>();

  protected readonly euros = euros;
  protected readonly dateCourte = dateCourte;
  protected readonly libellesEtats = LIBELLES_ETATS;
  /** `undefined` pendant le chargement, `null` si les factures n'ont pas pu être lues. */
  protected readonly factures = signal<readonly ResumeFacture[] | null | undefined>(undefined);

  constructor() {
    effect(() => {
      void this.charger(this.patientId());
    });
  }

  private async charger(patientId: string): Promise<void> {
    this.factures.set(undefined);
    try {
      this.factures.set(await firstValueFrom(this.facturation.duPatient(patientId)));
    } catch {
      this.factures.set(null);
    }
  }
}
