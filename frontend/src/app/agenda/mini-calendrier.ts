import { Component, computed, effect, input, output, signal } from '@angular/core';
import { jourLisible, moisLisible, numeroDuJour } from './agenda.service';
import { grilleDuMois, lundiDe } from './disponibilites';

const JOURS_ENTETE = ['L', 'M', 'M', 'J', 'V', 'S', 'D'] as const;
const NOMS_JOURS = ['lundi', 'mardi', 'mercredi', 'jeudi', 'vendredi', 'samedi', 'dimanche'];

/**
 * Mini-calendrier d'un mois, pour choisir un jour d'un clic. Le jour choisi, la semaine affichée et
 * aujourd'hui sont mis en évidence. La semaine commence le lundi.
 */
@Component({
  selector: 'app-mini-calendrier',
  templateUrl: './mini-calendrier.html',
})
export class MiniCalendrier {
  /** Jour sélectionné, AAAA-MM-JJ. */
  readonly selection = input.required<string>();
  readonly aujourdhui = input.required<string>();
  /** Vrai si toute la semaine du jour sélectionné est affichée. */
  readonly semaine = input(false);

  readonly choisi = output<string>();

  protected readonly entetes = JOURS_ENTETE;
  protected readonly nomsJours = NOMS_JOURS;
  protected readonly numeroDuJour = numeroDuJour;
  protected readonly jourLisible = jourLisible;

  /** Premier jour du mois affiché, AAAA-MM-01. */
  protected readonly mois = signal('');

  protected readonly titre = computed(() => moisLisible(this.mois()));
  protected readonly semaines = computed(() => {
    const [annee, mois] = this.mois().split('-').map(Number);
    return grilleDuMois(annee!, mois!);
  });
  private readonly lundiSelection = computed(() => lundiDe(this.selection()));

  constructor() {
    effect(() => this.mois.set(`${this.selection().substring(0, 7)}-01`));
  }

  protected changerMois(decalage: number): void {
    const [annee, mois] = this.mois().split('-').map(Number);
    const date = new Date(Date.UTC(annee!, mois! - 1 + decalage, 1));
    this.mois.set(date.toISOString().substring(0, 10));
  }

  protected horsDuMois(jour: string): boolean {
    return jour.substring(0, 7) !== this.mois().substring(0, 7);
  }

  protected dansLaSelection(jour: string): boolean {
    return this.semaine() ? lundiDe(jour) === this.lundiSelection() : jour === this.selection();
  }
}
