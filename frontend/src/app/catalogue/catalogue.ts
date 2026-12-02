import { Component, ElementRef, OnInit, computed, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Observable, firstValueFrom } from 'rxjs';
import { champEnErreur, dateDuJour, focaliserPremierChampInvalide } from '../commun/formulaires';
import { SessionService, messageErreur } from '../identite/session';
import {
  ActeCatalogue,
  CatalogueService,
  LIBELLES_PERIODES,
  SaisieTarif,
  Tarif,
  dateCourte,
  euros,
} from './catalogue.service';

/** Montant en euros, positif ou nul, avec deux décimales au plus. */
const VALIDATEURS_MONTANT = [
  Validators.required,
  Validators.min(0),
  Validators.pattern(/^\d+([.,]\d{1,2})?$/),
];

type FormulaireTarif = FormGroup<{
  montant: FormControl<string>;
  baseRemboursement: FormControl<string>;
  debutValidite: FormControl<string>;
}>;

function nombre(saisie: string): number {
  return Number(saisie.replace(',', '.'));
}

/** La base de remboursement ne dépasse pas le montant de l'acte, comme le vérifie le serveur. */
function baseInferieureAuMontant(groupe: AbstractControl): ValidationErrors | null {
  const { montant, baseRemboursement } = (groupe as FormulaireTarif).getRawValue();
  if (!montant || !baseRemboursement) {
    return null;
  }
  return nombre(baseRemboursement) > nombre(montant) ? { baseSuperieure: true } : null;
}

function formulaireTarif(debut: string): FormulaireTarif {
  return new FormGroup(
    {
      montant: new FormControl('', { nonNullable: true, validators: VALIDATEURS_MONTANT }),
      baseRemboursement: new FormControl('', {
        nonNullable: true,
        validators: VALIDATEURS_MONTANT,
      }),
      debutValidite: new FormControl(debut, {
        nonNullable: true,
        validators: [Validators.required],
      }),
    },
    { validators: baseInferieureAuMontant },
  );
}

function saisieTarif(formulaire: FormulaireTarif): SaisieTarif {
  const { montant, baseRemboursement, debutValidite } = formulaire.getRawValue();
  return {
    montant: nombre(montant),
    baseRemboursement: nombre(baseRemboursement),
    debutValidite,
  };
}

function demain(): string {
  const date = new Date();
  date.setDate(date.getDate() + 1);
  return dateDuJour(date);
}

/**
 * Catalogue des actes, lu par tous les rôles. L'administrateur ajoute un acte, le modifie ou le
 * désactive, et programme un nouveau tarif. Un tarif ne change jamais : un nouveau prix commence au
 * plus tôt demain, et seul le dernier tarif prévu peut être retiré.
 */
@Component({
  selector: 'app-catalogue',
  imports: [ReactiveFormsModule],
  templateUrl: './catalogue.html',
})
export class Catalogue implements OnInit {
  private readonly catalogue = inject(CatalogueService);
  private readonly session = inject(SessionService);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly enErreur = champEnErreur;
  protected readonly euros = euros;
  protected readonly dateCourte = dateCourte;
  protected readonly libellesPeriodes = LIBELLES_PERIODES;

  protected readonly actes = signal<readonly ActeCatalogue[]>([]);
  protected readonly charge = signal(false);
  protected readonly recherche = signal('');
  protected readonly message = signal<string | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly creationOuverte = signal(false);
  /** Acte dont le détail et l'historique des tarifs sont affichés. */
  protected readonly idOuvert = signal<string | null>(null);

  protected readonly estAdmin = computed(() => this.session.utilisateur()?.role === 'ADMIN');
  protected readonly acteOuvert = computed(
    () => this.actes().find((acte) => acte.id === this.idOuvert()) ?? null,
  );
  protected readonly actesAffiches = computed(() => {
    const texte = normaliser(this.recherche());
    return texte
      ? this.actes().filter((acte) => normaliser(`${acte.code} ${acte.libelle}`).includes(texte))
      : this.actes();
  });

  protected readonly nouvelActe = new FormGroup({
    code: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/^\s*[A-Za-z]{4}\d{3}\s*$/)],
    }),
    libelle: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(120)],
    }),
    porteSurDent: new FormControl(false, { nonNullable: true }),
    invasif: new FormControl(false, { nonNullable: true }),
    tarif: formulaireTarif(dateDuJour()),
  });

  protected readonly modification = new FormGroup({
    libelle: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(120)],
    }),
    porteSurDent: new FormControl(false, { nonNullable: true }),
    invasif: new FormControl(false, { nonNullable: true }),
  });

  protected readonly nouveauTarif = formulaireTarif(demain());

  ngOnInit(): void {
    void this.charger();
  }

  private async charger(): Promise<void> {
    try {
      this.actes.set(await firstValueFrom(this.catalogue.actes()));
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'Le catalogue n’a pas pu être chargé.'));
    } finally {
      this.charge.set(true);
    }
  }

  protected rechercher(evenement: Event): void {
    this.recherche.set((evenement.target as HTMLInputElement).value);
  }

  /** Prochain tarif programmé, s'il existe. */
  protected prochainTarif(acte: ActeCatalogue): Tarif | null {
    return acte.tarifs.find((tarif) => tarif.periode === 'A_VENIR') ?? null;
  }

  /** Seul le dernier tarif, s'il n'a pas commencé, peut être retiré, et jamais le seul tarif. */
  protected retirable(acte: ActeCatalogue, tarif: Tarif): boolean {
    return (
      tarif.periode === 'A_VENIR' && acte.tarifs.length > 1 && acte.tarifs.at(-1)?.id === tarif.id
    );
  }

  protected ouvrir(acte: ActeCatalogue): void {
    if (this.idOuvert() === acte.id) {
      this.idOuvert.set(null);
      return;
    }
    this.idOuvert.set(acte.id);
    this.modification.reset({
      libelle: acte.libelle,
      porteSurDent: acte.porteSurDent,
      invasif: acte.invasif,
    });
    this.nouveauTarif.reset({ montant: '', baseRemboursement: '', debutValidite: demain() });
  }

  protected ouvrirCreation(): void {
    this.nouvelActe.reset();
    this.nouvelActe.controls.tarif.controls.debutValidite.setValue(dateDuJour());
    this.creationOuverte.set(true);
  }

  protected async creer(): Promise<void> {
    if (this.nouvelActe.invalid) {
      this.nouvelActe.markAllAsTouched();
      focaliserPremierChampInvalide(
        this.element.nativeElement.querySelector<HTMLElement>('#formulaire-acte'),
      );
      return;
    }
    const { code, libelle, porteSurDent, invasif } = this.nouvelActe.getRawValue();
    const codeNormalise = code.trim().toUpperCase();
    if (
      await this.executer(
        this.catalogue.creer(
          codeNormalise,
          { libelle, porteSurDent, invasif },
          saisieTarif(this.nouvelActe.controls.tarif),
        ),
        'L’acte n’a pas pu être ajouté.',
        `Acte ${codeNormalise} ajouté au catalogue.`,
      )
    ) {
      this.creationOuverte.set(false);
    }
  }

  protected async modifier(acte: ActeCatalogue): Promise<void> {
    if (this.modification.invalid) {
      this.modification.markAllAsTouched();
      return;
    }
    await this.executer(
      this.catalogue.modifier(acte, this.modification.getRawValue(), acte.actif),
      'L’acte n’a pas pu être modifié.',
      `Acte ${acte.code} enregistré.`,
    );
  }

  protected async basculer(acte: ActeCatalogue): Promise<void> {
    const { libelle, porteSurDent, invasif } = acte;
    await this.executer(
      this.catalogue.modifier(acte, { libelle, porteSurDent, invasif }, !acte.actif),
      'L’acte n’a pas pu être modifié.',
      acte.actif ? `Acte ${acte.code} désactivé.` : `Acte ${acte.code} réactivé.`,
    );
  }

  protected async ajouterTarif(acte: ActeCatalogue): Promise<void> {
    if (this.nouveauTarif.invalid) {
      this.nouveauTarif.markAllAsTouched();
      focaliserPremierChampInvalide(
        this.element.nativeElement.querySelector<HTMLElement>('#formulaire-tarif'),
      );
      return;
    }
    const saisie = saisieTarif(this.nouveauTarif);
    if (
      await this.executer(
        this.catalogue.ajouterTarif(acte, saisie),
        'Le tarif n’a pas pu être programmé.',
        `Nouveau tarif de ${acte.code} programmé à partir du ${dateCourte(saisie.debutValidite)}.`,
      )
    ) {
      this.nouveauTarif.reset({ montant: '', baseRemboursement: '', debutValidite: demain() });
    }
  }

  protected async retirerTarif(acte: ActeCatalogue, tarif: Tarif): Promise<void> {
    await this.executer(
      this.catalogue.retirerTarif(acte, tarif),
      'Le tarif n’a pas pu être retiré.',
      `Tarif prévu au ${dateCourte(tarif.debutValidite)} retiré.`,
    );
  }

  /** Exécute une écriture, affiche son résultat et recharge le catalogue. Vrai si elle a réussi. */
  private async executer(
    action: Observable<unknown>,
    echec: string,
    succes: string,
  ): Promise<boolean> {
    this.enCours.set(true);
    this.message.set(null);
    this.erreur.set(null);
    try {
      await firstValueFrom(action);
      this.message.set(succes);
      return true;
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, echec));
      return false;
    } finally {
      await this.charger();
      this.enCours.set(false);
    }
  }
}

/** Minuscules sans accents, pour une recherche tolérante. */
function normaliser(texte: string): string {
  return texte.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();
}
