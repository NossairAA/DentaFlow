import {
  Component,
  DestroyRef,
  InjectionToken,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { euros } from '../catalogue/catalogue.service';
import { FacturationService, LIBELLES_ETATS, ResumeFacture } from './facturation.service';

type Etat =
  | { readonly type: 'chargement' }
  | { readonly type: 'facture'; readonly facture: ResumeFacture }
  | { readonly type: 'absente' }
  | { readonly type: 'erreur' };

/** Nombre de recherches de la facture avant de conclure à son absence. */
export const TENTATIVES_RECHERCHE_FACTURE = 5;

/** Délai entre deux recherches, en millisecondes. Remplaçable dans les tests. */
export const DELAI_RECHERCHE_FACTURE = new InjectionToken<number>('DELAI_RECHERCHE_FACTURE', {
  providedIn: 'root',
  factory: () => 1000,
});

/**
 * Lien vers la facture d'un rendez-vous terminé, affiché dans le panneau de l'agenda. La facture est
 * émise de façon asynchrone, juste après la fin du rendez-vous : le panneau peut s'ouvrir avant elle.
 * Tant qu'elle est absente, la recherche est reprise quelques fois avant de conclure à une séance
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
          >Pas de facture : aucun acte enregistré pour ce rendez-vous.</span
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
  private readonly delai = inject(DELAI_RECHERCHE_FACTURE);
  private detruit = false;

  readonly rendezVousId = input.required<string>();

  protected readonly euros = euros;
  protected readonly libellesEtats = LIBELLES_ETATS;
  protected readonly etat = signal<Etat>({ type: 'chargement' });

  constructor() {
    inject(DestroyRef).onDestroy(() => (this.detruit = true));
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
    for (let tentative = 1; tentative <= TENTATIVES_RECHERCHE_FACTURE; tentative++) {
      if (tentative > 1) {
        await new Promise((resolve) => setTimeout(resolve, this.delai));
      }
      if (this.obsolete(rendezVousId)) {
        return;
      }
      let facture: ResumeFacture | null;
      try {
        facture = await firstValueFrom(this.facturation.duRendezVous(rendezVousId));
      } catch {
        if (!this.obsolete(rendezVousId)) {
          this.etat.set({ type: 'erreur' });
        }
        return;
      }
      if (this.obsolete(rendezVousId)) {
        return;
      }
      if (facture) {
        this.etat.set({ type: 'facture', facture });
        return;
      }
    }
    this.etat.set({ type: 'absente' });
  }

  /** Vrai si le composant est détruit ou affiche désormais un autre rendez-vous. */
  private obsolete(rendezVousId: string): boolean {
    return this.detruit || rendezVousId !== this.rendezVousId();
  }
}
