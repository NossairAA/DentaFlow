import { Component, computed, input, output, signal } from '@angular/core';
import {
  LIBELLES_MOTIFS,
  LIBELLES_SPECIALITES,
  LIBELLES_STATUTS,
  Praticien,
  RendezVous,
} from './agenda.service';
import { CreneauDisponible, Intervalle, heureDe, intervalleDe } from './disponibilites';

/** Hauteur d'un quart d'heure dans la grille, en rem. Le CSS garde la même valeur. */
export const HAUTEUR_QUART_REM = 1.25;

/** Colonne d'un praticien : ses rendez-vous actifs et ses créneaux cliquables. */
export interface ColonneGrille {
  readonly praticien: Praticien;
  readonly rendezVous: readonly RendezVous[];
  /** Quarts d'heure libres pour une prise, hors déplacement. */
  readonly libres: readonly number[];
  /** Débuts possibles pour le rendez-vous déplacé, null hors déplacement. */
  readonly disponibles: readonly CreneauDisponible[] | null;
}

/** Créneau désigné dans la grille : une colonne et une minute de début. */
export interface CreneauGrille {
  readonly praticienId: string;
  readonly debut: number;
}

/** Bloc fantôme affiché à l'emplacement visé : nouveau rendez-vous ou déplacement. */
export interface Apercu extends CreneauGrille {
  readonly duree: number;
  readonly libelle: string;
}

/**
 * Grille horaire d'un jour : une colonne par praticien, un quart d'heure par ligne. Les rendez-vous
 * sont placés à leur heure, à la hauteur de leur durée. Hors déplacement, un clic sur un quart
 * d'heure libre propose une prise. Pendant un déplacement, seuls les débuts où le rendez-vous tient
 * entièrement sont proposés, au clic ou par glisser-déposer.
 *
 * Les créneaux sont hors de l'ordre de tabulation : au clavier, la prise et le déplacement passent
 * par les formulaires du panneau, qui proposent les mêmes créneaux.
 */
@Component({
  selector: 'app-grille-agenda',
  templateUrl: './grille-agenda.html',
})
export class GrilleAgenda {
  readonly etendue = input.required<Intervalle>();
  readonly fermetures = input.required<readonly Intervalle[]>();
  readonly pas = input.required<number>();
  readonly colonnes = input.required<readonly ColonneGrille[]>();
  readonly libellesFauteuils = input.required<ReadonlyMap<string, string>>();
  readonly deplace = input<RendezVous | null>(null);
  readonly selection = input<string | null>(null);
  readonly apercu = input<Apercu | null>(null);
  readonly maintenant = input<number | null>(null);

  readonly creneauChoisi = output<CreneauGrille>();
  readonly rendezVousChoisi = output<RendezVous>();
  readonly glissementCommence = output<RendezVous>();
  readonly depot = output<CreneauGrille>();

  protected readonly libellesMotifs = LIBELLES_MOTIFS;
  protected readonly libellesStatuts = LIBELLES_STATUTS;
  protected readonly libellesSpecialites = LIBELLES_SPECIALITES;
  protected readonly heureDe = heureDe;

  /** Créneau survolé pendant un déplacement, pour y montrer le rendez-vous en aperçu. */
  protected readonly survol = signal<CreneauGrille | null>(null);

  protected readonly hauteur = computed(() => this.rem(this.etendue().fin));

  /** Graduations de la colonne des heures : une par demi-heure. */
  protected readonly graduations = computed(() => {
    const { debut, fin } = this.etendue();
    const premiere = Math.ceil(debut / 30) * 30;
    const liste: number[] = [];
    for (let minute = premiere; minute < fin; minute += 30) {
      liste.push(minute);
    }
    return liste;
  });

  /** Aperçu du déplacement survolé, sinon aperçu fourni par la page. */
  protected readonly apercuAffiche = computed<Apercu | null>(() => {
    const deplace = this.deplace();
    const survol = this.survol();
    if (deplace && survol) {
      return { ...survol, duree: deplace.dureeMinutes, libelle: 'Nouvelle place' };
    }
    return this.apercu();
  });

  /** Position verticale d'une minute de la journée, en rem. */
  protected rem(minute: number): number {
    return ((minute - this.etendue().debut) / this.pas()) * HAUTEUR_QUART_REM;
  }

  protected hauteurDe(duree: number): number {
    return (duree / this.pas()) * HAUTEUR_QUART_REM;
  }

  protected haut(rdv: RendezVous): number {
    return this.rem(intervalleDe(rdv).debut);
  }

  protected hauteurRdv(rdv: RendezVous): number {
    const { debut, fin } = intervalleDe(rdv);
    return this.hauteurDe(fin - debut);
  }

  protected visible(minute: number | null): minute is number {
    return minute !== null && minute >= this.etendue().debut && minute <= this.etendue().fin;
  }

  protected deplacable(rdv: RendezVous): boolean {
    return rdv.statut === 'PLANIFIE';
  }

  /** Fin et statut, lus par les lecteurs d'écran après le texte visible du bloc. */
  protected complementBloc(rdv: RendezVous): string {
    return `, jusqu’à ${heureDe(intervalleDe(rdv).fin)}, ${LIBELLES_STATUTS[rdv.statut]}`;
  }

  protected commencerGlissement(evenement: DragEvent, rdv: RendezVous): void {
    if (!this.deplacable(rdv)) {
      evenement.preventDefault();
      return;
    }
    evenement.dataTransfer?.setData('text/plain', rdv.id);
    if (evenement.dataTransfer) {
      evenement.dataTransfer.effectAllowed = 'move';
    }
    this.glissementCommence.emit(rdv);
  }

  protected survoler(evenement: DragEvent | null, creneau: CreneauGrille): void {
    evenement?.preventDefault();
    if (evenement?.dataTransfer) {
      evenement.dataTransfer.dropEffect = 'move';
    }
    const actuel = this.survol();
    if (actuel?.praticienId !== creneau.praticienId || actuel.debut !== creneau.debut) {
      this.survol.set(creneau);
    }
  }

  protected quitter(): void {
    this.survol.set(null);
  }

  protected deposer(evenement: DragEvent | null, creneau: CreneauGrille): void {
    evenement?.preventDefault();
    this.survol.set(null);
    this.depot.emit(creneau);
  }
}
