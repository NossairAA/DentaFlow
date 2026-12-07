import {
  Component,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, firstValueFrom } from 'rxjs';
import { dateCourte, euros } from '../catalogue/catalogue.service';
import { champEnErreur, focaliserPremierChampInvalide } from '../commun/formulaires';
import { SessionService, messageErreur } from '../identite/session';
import { ActeOublie } from '../odontogramme/acte-oublie';
import {
  Facture,
  FacturationService,
  LIBELLES_ETATS,
  LIBELLES_MODES,
  MODES_PAIEMENT,
  ModePaiement,
  dateHeure,
  montantPourSaisie,
  montantSaisi,
  nouvelleCle,
} from './facturation.service';

/** Montant en euros strictement positif, avec deux décimales au plus. */
const VALIDATEURS_MONTANT = [Validators.required, Validators.pattern(/^\s*\d+([.,]\d{1,2})?\s*$/)];

function montantPositif(controle: AbstractControl<string>): ValidationErrors | null {
  return controle.value && montantSaisi(controle.value) <= 0 ? { nul: true } : null;
}

/**
 * Détail d'une facture : lignes figées, prise en charge, paiements, avoirs et reste dû. Le dentiste
 * et le secrétariat enregistrent un paiement ou émettent un avoir, chacun plafonné au reste dû.
 *
 * <p>Le dentiste ajoute un acte oublié pendant la séance : une facture complémentaire est émise et
 * citée ici, la facture affichée ne change pas (ADR-0021).
 *
 * <p>Chaque saisie de paiement porte une clé d'idempotence. Elle est conservée si l'envoi échoue,
 * pour qu'un nouvel essai ne crée jamais un second paiement, et renouvelée après un succès.
 */
@Component({
  selector: 'app-facture',
  imports: [ReactiveFormsModule, RouterLink, ActeOublie],
  templateUrl: './facture.html',
})
export class FacturePage {
  private readonly facturation = inject(FacturationService);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly session = inject(SessionService);

  readonly id = input.required<string>();

  protected readonly enErreur = champEnErreur;
  protected readonly euros = euros;
  protected readonly dateCourte = dateCourte;
  protected readonly dateHeure = dateHeure;
  protected readonly libellesEtats = LIBELLES_ETATS;
  protected readonly libellesModes = LIBELLES_MODES;
  protected readonly modes = MODES_PAIEMENT;

  protected readonly facture = signal<Facture | null>(null);
  protected readonly charge = signal(false);
  protected readonly message = signal<string | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly saisieOuverte = signal<'paiement' | 'avoir' | null>(null);

  /** Seul un dentiste ajoute un acte oublié, et seulement à partir de la facture initiale. */
  protected readonly ajoutActePossible = computed(
    () => this.session.utilisateur()?.role === 'DENTISTE' && !this.facture()?.factureOrigine,
  );

  /** Clé de la saisie de paiement en cours, renouvelée seulement après un paiement enregistré. */
  private cle = nouvelleCle();

  protected readonly paiement = new FormGroup({
    montant: new FormControl('', {
      nonNullable: true,
      validators: [...VALIDATEURS_MONTANT, montantPositif],
    }),
    mode: new FormControl<ModePaiement>('CARTE', { nonNullable: true }),
  });

  protected readonly avoir = new FormGroup({
    montant: new FormControl('', {
      nonNullable: true,
      validators: [...VALIDATEURS_MONTANT, montantPositif],
    }),
    motif: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(3), Validators.maxLength(300)],
    }),
  });

  constructor() {
    // Le lien vers une facture initiale ou complémentaire réutilise la page : on recharge à chaque
    // changement d'identifiant.
    effect(() => {
      const id = this.id();
      untracked(() => void this.charger(id));
    });
  }

  /** Recharge la facture après l'ajout d'un acte oublié, pour citer la facture complémentaire. */
  protected async apresAjout(): Promise<void> {
    const avant = this.facture()?.complements?.length ?? 0;
    for (let essai = 0; essai < 5; essai++) {
      await new Promise((resolve) => setTimeout(resolve, 1000));
      const lue = await firstValueFrom(this.facturation.facture(this.id())).catch(() => null);
      if (lue && (lue.complements?.length ?? 0) > avant) {
        this.facture.set(lue);
        return;
      }
    }
  }

  private async charger(id: string): Promise<void> {
    this.charge.set(false);
    this.facture.set(null);
    this.saisieOuverte.set(null);
    this.message.set(null);
    this.erreur.set(null);
    try {
      this.facture.set(await firstValueFrom(this.facturation.facture(id)));
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'La facture n’a pas pu être chargée.'));
    } finally {
      this.charge.set(true);
    }
  }

  protected ouvrirPaiement(facture: Facture): void {
    this.message.set(null);
    this.erreur.set(null);
    this.cle = nouvelleCle();
    this.paiement.reset({ montant: montantPourSaisie(facture.resteDu), mode: 'CARTE' });
    this.saisieOuverte.set('paiement');
  }

  protected ouvrirAvoir(): void {
    this.message.set(null);
    this.erreur.set(null);
    this.avoir.reset({ montant: '', motif: '' });
    this.saisieOuverte.set('avoir');
  }

  protected fermer(): void {
    this.saisieOuverte.set(null);
  }

  /** Taux de 0 à 1 affiché en pourcentage entier, par exemple 60. */
  protected pourcentage(taux: number): number {
    return Math.round(taux * 100);
  }

  /** Vrai si le montant saisi dépasse le reste dû, contrôlé aussi par le serveur. */
  protected depasse(controle: AbstractControl<string>, facture: Facture): boolean {
    return controle.valid && montantSaisi(controle.value) > facture.resteDu;
  }

  protected async encaisser(facture: Facture): Promise<void> {
    const montant = this.paiement.controls.montant;
    if (this.paiement.invalid || this.depasse(montant, facture)) {
      this.paiement.markAllAsTouched();
      focaliserPremierChampInvalide(
        this.element.nativeElement.querySelector<HTMLElement>('#formulaire-paiement'),
      );
      return;
    }
    const { mode } = this.paiement.getRawValue();
    const valeur = montantSaisi(montant.value);
    if (
      await this.executer(
        this.facturation.encaisser(facture.id, valeur, mode, this.cle),
        'Le paiement n’a pas pu être enregistré.',
        `Paiement de ${euros(valeur)} enregistré.`,
      )
    ) {
      this.cle = nouvelleCle();
      this.saisieOuverte.set(null);
    }
  }

  protected async crediter(facture: Facture): Promise<void> {
    const montant = this.avoir.controls.montant;
    if (this.avoir.invalid || this.depasse(montant, facture)) {
      this.avoir.markAllAsTouched();
      focaliserPremierChampInvalide(
        this.element.nativeElement.querySelector<HTMLElement>('#formulaire-avoir'),
      );
      return;
    }
    const valeur = montantSaisi(montant.value);
    if (
      await this.executer(
        this.facturation.emettreAvoir(facture.id, valeur, this.avoir.controls.motif.value.trim()),
        'L’avoir n’a pas pu être émis.',
        `Avoir de ${euros(valeur)} émis.`,
      )
    ) {
      this.saisieOuverte.set(null);
    }
  }

  /** Exécute une écriture et affiche la facture renvoyée. Vrai si elle a réussi. */
  private async executer(
    action: Observable<Facture>,
    echec: string,
    succes: string,
  ): Promise<boolean> {
    this.enCours.set(true);
    this.message.set(null);
    this.erreur.set(null);
    try {
      this.facture.set(await firstValueFrom(action));
      this.message.set(succes);
      return true;
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, echec));
      return false;
    } finally {
      this.enCours.set(false);
    }
  }
}
