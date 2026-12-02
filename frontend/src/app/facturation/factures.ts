import { Component, ElementRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { EMPTY, Subject, catchError, debounceTime, finalize, map, switchMap } from 'rxjs';
import { dateCourte, euros } from '../catalogue/catalogue.service';
import { messageErreur } from '../identite/session';
import { FacturationService, LIBELLES_ETATS, PageFactures } from './facturation.service';

const TAILLE_PAGE = 20;
/** Délai après la dernière frappe avant d'interroger le serveur. Chaque recherche est journalisée. */
const DELAI_RECHERCHE_MS = 300;

interface Demande {
  readonly texte: string;
  readonly aRegler: boolean;
  readonly numero: number;
}

/**
 * Liste des factures, de la plus récente à la plus ancienne. Par défaut, seules les factures qui ont
 * un reste dû sont affichées. La recherche porte sur le nom ou le prénom du patient, ou sur le numéro.
 */
@Component({
  selector: 'app-factures',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './factures.html',
})
export class Factures {
  private readonly facturation = inject(FacturationService);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly euros = euros;
  protected readonly dateCourte = dateCourte;
  protected readonly libellesEtats = LIBELLES_ETATS;

  protected readonly page = signal<PageFactures | null>(null);
  protected readonly numeroPage = signal(0);
  protected readonly pages = computed(() => {
    const page = this.page();
    return page ? Math.max(1, Math.ceil(page.total / page.taille)) : 1;
  });
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected readonly recherche = new FormGroup({
    texte: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(100)] }),
    aRegler: new FormControl(true, { nonNullable: true }),
  });

  private readonly demandes = new Subject<Demande>();

  constructor() {
    this.demandes
      .pipe(
        switchMap((demande) => {
          this.chargement.set(true);
          this.erreur.set(null);
          return this.facturation
            .rechercher(demande.texte, demande.aRegler, demande.numero, TAILLE_PAGE)
            .pipe(
              map((page) => ({ page, numero: demande.numero })),
              catchError((erreur: unknown) => {
                this.erreur.set(messageErreur(erreur, 'Les factures n’ont pas pu être chargées.'));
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
      .subscribe(() => this.charger(0));

    this.charger(0);
  }

  protected charger(numero: number): void {
    const { texte, aRegler } = this.recherche.getRawValue();
    this.demandes.next({ texte: texte.trim(), aRegler, numero });
  }

  protected effacerRecherche(): void {
    this.recherche.controls.texte.setValue('');
    this.element.nativeElement.querySelector<HTMLInputElement>('#recherche-facture')?.focus();
  }
}
