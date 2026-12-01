import {
  Component,
  ElementRef,
  Injector,
  afterNextRender,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import {
  EMPTY,
  Subject,
  catchError,
  debounceTime,
  finalize,
  firstValueFrom,
  map,
  switchMap,
} from 'rxjs';
import { focaliserPremierChampInvalide } from '../commun/formulaires';
import { messageErreur } from '../identite/session';
import { ChampsIdentite, formulaireIdentite, saisieIdentite } from './champs-identite';
import {
  PagePatients,
  PatientsService,
  initialesPatient,
  naissanceEtAge,
} from './patients.service';

const TAILLE_PAGE = 20;
const LONGUEUR_MINIMALE_RECHERCHE = 2;
/** Délai après la dernière frappe avant d'interroger le serveur. Chaque recherche est journalisée. */
const DELAI_RECHERCHE_MS = 300;

interface Demande {
  readonly texte: string;
  readonly inclureArchives: boolean;
  readonly numero: number;
}

/**
 * Liste des patients. La recherche part pendant la frappe, après une courte pause, et annule la
 * requête précédente. Le formulaire de création s'ouvre à la demande, au-dessus de la liste.
 */
@Component({
  selector: 'app-liste-patients',
  imports: [ReactiveFormsModule, RouterLink, ChampsIdentite],
  templateUrl: './liste-patients.html',
})
export class ListePatients {
  private readonly patients = inject(PatientsService);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly naissanceEtAge = naissanceEtAge;
  protected readonly initialesPatient = initialesPatient;
  protected readonly longueurMinimale = LONGUEUR_MINIMALE_RECHERCHE;

  protected readonly page = signal<PagePatients | null>(null);
  protected readonly numeroPage = signal(0);
  protected readonly pages = computed(() => {
    const page = this.page();
    return page ? Math.max(1, Math.ceil(page.total / page.taille)) : 1;
  });
  protected readonly chargement = signal(false);
  protected readonly rechercheTropCourte = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly erreurCreation = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly creationOuverte = signal(false);

  protected readonly recherche = new FormGroup({
    texte: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(100)] }),
    inclureArchives: new FormControl(false, { nonNullable: true }),
  });

  protected readonly creation = formulaireIdentite();

  private readonly demandes = new Subject<Demande>();
  /** Critères de la dernière recherche envoyée, pour ne pas la répéter à l'identique. */
  private derniersCriteres: string | null = null;

  constructor() {
    this.demandes
      .pipe(
        switchMap((demande) => {
          this.chargement.set(true);
          this.erreur.set(null);
          return this.patients
            .rechercher(demande.texte, demande.inclureArchives, demande.numero, TAILLE_PAGE)
            .pipe(
              map((page) => ({ page, numero: demande.numero })),
              catchError((erreur: unknown) => {
                this.erreur.set(
                  messageErreur(erreur, 'La liste des patients n’a pas pu être chargée.'),
                );
                return EMPTY;
              }),
              finalize(() => this.chargement.set(false)),
            );
        }),
        takeUntilDestroyed(),
      )
      .subscribe(({ page, numero }) => {
        this.page.set(page);
        this.numeroPage.set(numero);
      });

    this.recherche.valueChanges
      .pipe(debounceTime(DELAI_RECHERCHE_MS), takeUntilDestroyed())
      .subscribe(() => this.rechercher(false));

    this.charger(0);
  }

  /** Lance la recherche. Sans `forcer`, une recherche identique à la précédente est ignorée. */
  protected rechercher(forcer = true): void {
    const { texte, inclureArchives } = this.recherche.getRawValue();
    const nettoye = texte.trim();
    const tropCourte = nettoye.length > 0 && nettoye.length < LONGUEUR_MINIMALE_RECHERCHE;
    this.rechercheTropCourte.set(tropCourte);
    if (tropCourte) {
      return;
    }
    if (!forcer && this.derniersCriteres === `${nettoye}|${inclureArchives}`) {
      return;
    }
    this.charger(0);
  }

  protected effacerRecherche(): void {
    this.recherche.controls.texte.setValue('');
    this.rechercher();
    this.element.nativeElement.querySelector<HTMLInputElement>('#recherche-patient')?.focus();
  }

  protected charger(numero: number): void {
    const { texte, inclureArchives } = this.recherche.getRawValue();
    const nettoye = texte.trim();
    this.derniersCriteres = `${nettoye}|${inclureArchives}`;
    this.demandes.next({ texte: nettoye, inclureArchives, numero });
  }

  protected ouvrirCreation(): void {
    this.creationOuverte.set(true);
    afterNextRender(() => document.getElementById('nouveau-nom')?.focus(), {
      injector: this.injector,
    });
  }

  protected fermerCreation(): void {
    this.creationOuverte.set(false);
    this.creation.reset();
    this.erreurCreation.set(null);
  }

  protected async creer(): Promise<void> {
    if (this.creation.invalid) {
      this.creation.markAllAsTouched();
      this.erreurCreation.set('Corrigez les champs signalés pour créer le dossier.');
      focaliserPremierChampInvalide(
        this.element.nativeElement.querySelector<HTMLElement>('#formulaire-creation'),
      );
      return;
    }
    this.enCours.set(true);
    this.erreurCreation.set(null);
    try {
      const patient = await firstValueFrom(this.patients.creer(saisieIdentite(this.creation)));
      await this.router.navigate(['/patients', patient.id]);
    } catch (erreur) {
      this.erreurCreation.set(messageErreur(erreur, 'Le dossier n’a pas pu être créé.'));
    } finally {
      this.enCours.set(false);
    }
  }
}
