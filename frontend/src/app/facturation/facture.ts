import { Component, ElementRef, OnInit, inject, input, signal } from '@angular/core';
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
import { messageErreur } from '../identite/session';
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
 * <p>Chaque saisie de paiement porte une clé d'idempotence. Elle est conservée si l'envoi échoue,
 * pour qu'un nouvel essai ne crée jamais un second paiement, et renouvelée après un succès.
 */
@Component({
  selector: 'app-facture',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './facture.html',
})
export class FacturePage implements OnInit {
  private readonly facturation = inject(FacturationService);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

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

  ngOnInit(): void {
    void this.charger();
  }

  private async charger(): Promise<void> {
    try {
      this.facture.set(await firstValueFrom(this.facturation.facture(this.id())));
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
