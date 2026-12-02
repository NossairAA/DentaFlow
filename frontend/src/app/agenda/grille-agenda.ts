import { Component, computed, input, output, signal } from '@angular/core';
import { LIBELLES_MOTIFS, LIBELLES_STATUTS, RendezVous } from './agenda.service';
import { CreneauDisponible, Intervalle, heureDe, intervalleDe } from './disponibilites';

/** Hauteur d'un quart d'heure dans la grille, en rem. Le CSS garde la même valeur. */
export const HAUTEUR_QUART_REM = 1.5;

/** Espace laissé entre deux rendez-vous qui se suivent, en rem. */
const ESPACE_REM = 0.125;

/**
 * Colonne de la grille : un praticien un jour donné. En vue jour, une colonne par praticien. En vue
 * semaine, une colonne par jour pour le praticien choisi.
 */
export interface ColonneGrille {
  readonly cle: string;
  readonly praticienId: string;
  readonly jour: string;
  /** Vue jour : nom du praticien. Vue semaine : jour de la semaine abrégé. */
  readonly titre: string;
  readonly sousTitre: string;
  /** Numéro du jour, affiché en grand en vue semaine. Null en vue jour. */
  readonly numero: number | null;
  readonly aujourdhui: boolean;
  readonly rendezVous: readonly RendezVous[];
  /** Rendez-vous déjà passés, estompés. */
  readonly passes: ReadonlySet<string>;
  /** Quarts d'heure libres pour une prise, hors déplacement. */
  readonly libres: readonly number[];
  /** Débuts possibles pour le rendez-vous déplacé, null hors déplacement. */
  readonly disponibles: readonly CreneauDisponible[] | null;
  /** Heures de fermeture du cabinet dans l'étendue de la grille, hachurées. */
  readonly fermetures: readonly Intervalle[];
  /** Minute courante pour la colonne d'aujourd'hui, sinon null. */
  readonly maintenant: number | null;
}

/** Créneau désigné dans la grille : une colonne, une minute de début et une durée. */
export interface CreneauGrille {
  readonly praticienId: string;
  readonly jour: string;
  readonly debut: number;
  readonly duree?: number;
}

/** Bloc fantôme affiché à l'emplacement visé : nouveau rendez-vous ou déplacement. */
export interface Apercu {
  readonly praticienId: string;
  readonly jour: string;
  readonly debut: number;
  readonly duree: number;
  readonly libelle: string;
}

/** Sélection en cours d'un créneau par glissement, du quart d'heure d'origine au quart survolé. */
interface Selection {
  readonly colonne: ColonneGrille;
  readonly origine: number;
  readonly courant: number;
}

/**
 * Grille horaire : une ligne par quart d'heure, des colonnes de rendez-vous placés à leur heure et
 * à la hauteur de leur durée. Hors déplacement, un clic sur un quart d'heure libre propose une prise
 * de 30 minutes, un glissement vers le bas choisit aussi la durée. Pendant un déplacement, seuls les
 * débuts où le rendez-vous tient entièrement sont proposés, au clic ou par glisser-déposer.
 *
 * Les créneaux sont hors de l'ordre de tabulation : au clavier, la prise et le déplacement passent
 * par les formulaires du panneau, qui proposent les mêmes créneaux.
 */
@Component({
  selector: 'app-grille-agenda',
  templateUrl: './grille-agenda.html',
  host: { '(document:pointerup)': 'terminerSelection()' },
})
export class GrilleAgenda {
  readonly etendue = input.required<Intervalle>();
  readonly pas = input.required<number>();
  readonly dureeMaximale = input(240);
  readonly colonnes = input.required<readonly ColonneGrille[]>();
  readonly libellesFauteuils = input.required<ReadonlyMap<string, string>>();
  readonly deplace = input<RendezVous | null>(null);
  readonly selection = input<string | null>(null);
  readonly apercu = input<Apercu | null>(null);

  readonly creneauChoisi = output<CreneauGrille>();
  readonly rendezVousChoisi = output<RendezVous>();
  readonly glissementCommence = output<RendezVous>();
  readonly depot = output<CreneauGrille>();

  protected readonly libellesMotifs = LIBELLES_MOTIFS;
  protected readonly libellesStatuts = LIBELLES_STATUTS;
  protected readonly heureDe = heureDe;

  /** Place survolée pendant un déplacement, pour y montrer le rendez-vous en aperçu. */
  protected readonly survol = signal<CreneauGrille | null>(null);
  /** Créneau en cours de sélection par glissement. */
  protected readonly enSelection = signal<Selection | null>(null);
  /** Un glissement vient de choisir un créneau : le clic qui suit est ignoré. */
  private clicIgnore = false;

  protected readonly hauteur = computed(() => this.rem(this.etendue().fin));

  /** Graduations de la colonne des heures : une par heure pleine. */
  protected readonly graduations = computed(() => {
    const { debut, fin } = this.etendue();
    const liste: number[] = [];
    for (let minute = Math.ceil(debut / 60) * 60; minute < fin; minute += 60) {
      liste.push(minute);
    }
    return liste;
  });

  /** Décalage des lignes de fond pour les aligner sur les heures pleines, en rem. */
  protected readonly decalageHeures = computed(() =>
    this.rem(Math.ceil(this.etendue().debut / 60) * 60),
  );

  protected readonly semaine = computed(() => this.colonnes().some((c) => c.numero !== null));

  /** Aperçu affiché : glissement de sélection, place survolée d'un déplacement, sinon celui de la page. */
  protected readonly apercuAffiche = computed<Apercu | null>(() => {
    const selection = this.enSelection();
    if (selection) {
      const { debut, duree } = this.bornes(selection);
      return {
        praticienId: selection.colonne.praticienId,
        jour: selection.colonne.jour,
        debut,
        duree,
        libelle: 'Nouveau rendez-vous',
      };
    }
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
    return this.rem(intervalleDe(rdv).debut) + ESPACE_REM / 2;
  }

  protected hauteurRdv(rdv: RendezVous): number {
    const { debut, fin } = intervalleDe(rdv);
    return Math.max(this.hauteurDe(fin - debut) - ESPACE_REM, HAUTEUR_QUART_REM / 2);
  }

  /** Mise en page du bloc selon la place disponible : une, deux ou trois lignes. */
  protected taille(rdv: RendezVous): 'xs' | 's' | 'm' {
    const quarts = rdv.dureeMinutes / this.pas();
    return quarts <= 1 ? 'xs' : quarts <= 2 ? 's' : 'm';
  }

  protected visible(minute: number | null): minute is number {
    return minute !== null && minute >= this.etendue().debut && minute <= this.etendue().fin;
  }

  protected deplacable(rdv: RendezVous): boolean {
    return rdv.statut === 'PLANIFIE';
  }

  protected nomPatient(rdv: RendezVous): string {
    return rdv.patient ? `${rdv.patient.nom} ${rdv.patient.prenom}` : 'Patient';
  }

  protected horaire(rdv: RendezVous): string {
    const { debut, fin } = intervalleDe(rdv);
    return `${heureDe(debut)} à ${heureDe(fin)}`;
  }

  /** État, lu par les lecteurs d'écran après le texte visible du bloc. */
  protected complementBloc(rdv: RendezVous): string {
    return `, ${LIBELLES_STATUTS[rdv.statut]}`;
  }

  // Prise par glissement

  protected commencerSelection(
    evenement: PointerEvent,
    colonne: ColonneGrille,
    debut: number,
  ): void {
    if (evenement.button !== 0) {
      return;
    }
    evenement.preventDefault();
    this.enSelection.set({ colonne, origine: debut, courant: debut });
  }

  protected etendreSelection(colonne: ColonneGrille, debut: number): void {
    const selection = this.enSelection();
    if (selection && selection.colonne.cle === colonne.cle && selection.courant !== debut) {
      this.enSelection.set({ ...selection, courant: debut });
    }
  }

  protected terminerSelection(): void {
    const selection = this.enSelection();
    if (!selection) {
      return;
    }
    this.enSelection.set(null);
    const { debut, duree } = this.bornes(selection);
    this.clicIgnore = true;
    this.creneauChoisi.emit({
      praticienId: selection.colonne.praticienId,
      jour: selection.colonne.jour,
      debut,
      duree,
    });
  }

  protected cliquerLibre(colonne: ColonneGrille, debut: number): void {
    if (this.clicIgnore) {
      this.clicIgnore = false;
      return;
    }
    this.creneauChoisi.emit({ praticienId: colonne.praticienId, jour: colonne.jour, debut });
  }

  /**
   * Créneau couvert par la sélection : du plus tôt au plus tard des deux quarts d'heure, sans
   * franchir un quart d'heure occupé, dans la limite de la durée maximale.
   */
  private bornes(selection: Selection): { debut: number; duree: number } {
    const pas = this.pas();
    const libres = new Set(selection.colonne.libres);
    const vers = selection.courant >= selection.origine ? pas : -pas;
    let bout = selection.origine;
    while (
      bout !== selection.courant &&
      libres.has(bout + vers) &&
      Math.abs(bout + vers - selection.origine) + pas <= this.dureeMaximale()
    ) {
      bout += vers;
    }
    const debut = Math.min(selection.origine, bout);
    return { debut, duree: Math.abs(bout - selection.origine) + pas };
  }

  // Déplacement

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
    if (
      actuel?.praticienId !== creneau.praticienId ||
      actuel.jour !== creneau.jour ||
      actuel.debut !== creneau.debut
    ) {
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
