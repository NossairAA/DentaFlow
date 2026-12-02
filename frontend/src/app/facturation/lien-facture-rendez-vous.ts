import { Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { euros } from '../catalogue/catalogue.service';
import { FacturationService, LIBELLES_ETATS, ResumeFacture } from './facturation.service';

type Etat =
  | { readonly type: 'chargement' }
  | { readonly type: 'facture'; readonly facture: ResumeFacture }
  | { readonly type: 'absente' }
  | { readonly type: 'erreur' };

/**
 * Lien vers la facture d'un rendez-vous terminé, affiché dans le panneau de l'agenda. La facture est
 * émise juste après la fin du rendez-vous : son absence signale une émission en cours ou une séance
 * sans acte.
 */
@Component({
  selector: 'app-lien-facture-rendez-vous',
  imports: [RouterLink],
  template: `
    @switch (etat().type) {
      @case ('chargement') {
        <span class="cellule-secondaire">Recherche de la facture…</span>
      }
      @case ('facture') {
        @if (facture(); as f) {
          <a [routerLink]="['/facturation', f.id]">Facture {{ f.numero }}</a>
          <span class="cellule-secondaire">
            {{ libellesEtats[f.etat] }}, reste dû {{ euros(f.resteDu) }}</span
          >
        }
      }
      @case ('absente') {
        <span class="cellule-secondaire"
          >Pas de facture : aucun acte enregistré, ou émission en cours.</span
        >
      }
      @case ('erreur') {
        <span class="cellule-secondaire">Facture indisponible.</span>
      }
    }
  `,
})
export class LienFactureRendezVous {
  private readonly facturation = inject(FacturationService);

  readonly rendezVousId = input.required<string>();

  protected readonly euros = euros;
  protected readonly libellesEtats = LIBELLES_ETATS;
  protected readonly etat = signal<Etat>({ type: 'chargement' });

  constructor() {
    effect(() => {
      void this.charger(this.rendezVousId());
    });
  }

  protected facture(): ResumeFacture | null {
    const etat = this.etat();
    return etat.type === 'facture' ? etat.facture : null;
  }

  private async charger(rendezVousId: string): Promise<void> {
    this.etat.set({ type: 'chargement' });
    try {
      const facture = await firstValueFrom(this.facturation.duRendezVous(rendezVousId));
      if (rendezVousId !== this.rendezVousId()) {
        return;
      }
      this.etat.set(facture ? { type: 'facture', facture } : { type: 'absente' });
    } catch {
      this.etat.set({ type: 'erreur' });
    }
  }
}
