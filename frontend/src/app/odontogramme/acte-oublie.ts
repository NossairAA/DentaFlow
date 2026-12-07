import { HttpClient } from '@angular/common/http';
import { Component, ElementRef, OnInit, inject, input, output, signal } from '@angular/core';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { ActeCatalogue, CatalogueService, dateCourte } from '../catalogue/catalogue.service';
import { champEnErreur, focaliserPremierChampInvalide } from '../commun/formulaires';
import { messageErreur } from '../identite/session';
import { ActeRealise, Face, LIBELLES_FACES } from './schema-dentaire.service';

/** Réponse du serveur : le dentiste connecté peut-il ajouter un acte oublié maintenant ? */
export interface OuvertureAjout {
  readonly possible: boolean;
  readonly dateSoin: string;
  readonly ouvertJusquAu: string | null;
  readonly raison: string | null;
}

export interface SaisieActeOublie {
  readonly code: string;
  readonly numeroDent: number | null;
  readonly faces: readonly Face[];
  readonly motif: string;
}

const FACES: readonly Face[] = ['M', 'O', 'D', 'V', 'L'];

/** Numéro FDI : 11 à 48 pour la denture permanente, 51 à 85 pour la denture temporaire. */
const NUMERO_FDI = /^\s*([1-4][1-8]|[5-8][1-5])\s*$/;

function urlRendezVous(patientId: string, rendezVousId: string): string {
  return `/api/v1/patients/${patientId}/rendez-vous/${rendezVousId}`;
}

type FormulaireActeOublie = FormGroup<{
  code: FormControl<string>;
  numeroDent: FormControl<string>;
  faces: FormGroup<Record<Face, FormControl<boolean>>>;
  motif: FormControl<string>;
}>;

/**
 * Ajout d'un acte oublié à un rendez-vous terminé, par son praticien, dans les 7 jours qui suivent
 * (ADR-0021). L'acte prend le tarif du jour du soin et une facture complémentaire est émise : la
 * facture initiale ne change jamais.
 *
 * <p>Le composant demande d'abord au serveur si l'ajout est possible. S'il ne l'est pas, il en donne
 * la raison sans proposer le formulaire.
 */
@Component({
  selector: 'app-acte-oublie',
  imports: [ReactiveFormsModule],
  template: `
    @if (ouverture(); as o) {
      @if (o.possible) {
        @if (!formulaireOuvert()) {
          <div class="actions">
            <button type="button" class="bouton" (click)="ouvrir()">Ajouter un acte oublié</button>
          </div>
          @if (o.ouvertJusquAu) {
            <p class="conseil">Possible jusqu’au {{ dateHeureCourte(o.ouvertJusquAu) }}.</p>
          }
        } @else {
          <form
            id="formulaire-acte-oublie"
            class="sous-formulaire"
            [formGroup]="formulaire"
            (ngSubmit)="ajouter()"
            novalidate
            aria-labelledby="titre-acte-oublie"
          >
            <h3 id="titre-acte-oublie">Ajouter un acte oublié</h3>
            <p class="conseil">
              Tarif du catalogue au {{ dateCourte(o.dateSoin) }}, jour du soin. Une facture
              complémentaire sera émise : la facture initiale ne change pas.
            </p>
            <div class="grille-champs">
              <div class="champ">
                <label for="oubli-code">Acte du catalogue</label>
                <select
                  id="oubli-code"
                  formControlName="code"
                  required
                  [attr.aria-invalid]="enErreur(formulaire.controls.code) || null"
                  [attr.aria-describedby]="
                    enErreur(formulaire.controls.code) ? 'oubli-code-erreur' : null
                  "
                  (change)="choisirActe()"
                >
                  <option value="" disabled>Choisir un acte</option>
                  @for (choix of actesCatalogue(); track choix.id) {
                    <option [value]="choix.code">{{ choix.code }} : {{ choix.libelle }}</option>
                  }
                </select>
                @if (enErreur(formulaire.controls.code)) {
                  <p class="erreur-champ" id="oubli-code-erreur">Choisissez un acte.</p>
                }
              </div>
              @if (acteChoisi()?.porteSurDent) {
                <div class="champ">
                  <label for="oubli-dent">Dent (notation FDI)</label>
                  <input
                    id="oubli-dent"
                    type="text"
                    inputmode="numeric"
                    maxlength="2"
                    formControlName="numeroDent"
                    required
                    [attr.aria-invalid]="enErreur(formulaire.controls.numeroDent) || null"
                    [attr.aria-describedby]="
                      enErreur(formulaire.controls.numeroDent) ? 'oubli-dent-erreur' : null
                    "
                  />
                  @if (enErreur(formulaire.controls.numeroDent)) {
                    <p class="erreur-champ" id="oubli-dent-erreur">
                      Numéro FDI attendu : 11 à 48, ou 51 à 85 pour une dent temporaire.
                    </p>
                  }
                </div>
              }
            </div>
            @if (acteChoisi()?.porteSurDent) {
              <fieldset class="champ champ-faces" formGroupName="faces">
                <legend class="libelle-champ">Faces concernées, facultatives</legend>
                <div class="choix-faces">
                  @for (face of faces; track face) {
                    <label class="champ-case">
                      <input type="checkbox" [formControlName]="face" />
                      <span
                        ><abbr [title]="libellesFaces[face]">{{ face }}</abbr>
                        <span class="visuellement-cache">{{ libellesFaces[face] }}</span></span
                      >
                    </label>
                  }
                </div>
              </fieldset>
            }
            <div class="champ">
              <label for="oubli-motif">Motif de l’ajout</label>
              <textarea
                id="oubli-motif"
                rows="2"
                maxlength="300"
                formControlName="motif"
                required
                [attr.aria-invalid]="enErreur(formulaire.controls.motif) || null"
                [attr.aria-describedby]="
                  enErreur(formulaire.controls.motif) ? 'oubli-motif-erreur' : null
                "
              ></textarea>
              @if (enErreur(formulaire.controls.motif)) {
                <p class="erreur-champ" id="oubli-motif-erreur">
                  Le motif compte de 3 à 300 caractères.
                </p>
              }
            </div>
            <div class="actions">
              <button type="submit" class="bouton bouton-principal" [disabled]="enCours()">
                Ajouter l’acte
              </button>
              <button type="button" class="bouton" (click)="fermer()">Annuler</button>
            </div>
          </form>
        }
      } @else if (o.raison) {
        <p class="conseil">Ajout d’un acte oublié impossible : {{ o.raison }}</p>
      }
    }
    <div aria-live="polite">
      @if (message(); as texte) {
        <p class="message message-succes" role="status">{{ texte }}</p>
      }
    </div>
    @if (erreur(); as texte) {
      <p class="message message-erreur" role="alert">{{ texte }}</p>
    }
  `,
})
export class ActeOublie implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly catalogue = inject(CatalogueService);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly patientId = input.required<string>();
  readonly rendezVousId = input.required<string>();

  /** Émis après l'ajout : la facture complémentaire suit, émise par le serveur. */
  readonly ajoute = output<ActeRealise>();

  protected readonly enErreur = champEnErreur;
  protected readonly dateCourte = dateCourte;
  protected readonly faces = FACES;
  protected readonly libellesFaces = LIBELLES_FACES;

  protected readonly ouverture = signal<OuvertureAjout | null>(null);
  protected readonly formulaireOuvert = signal(false);
  protected readonly actesCatalogue = signal<readonly ActeCatalogue[]>([]);
  protected readonly acteChoisi = signal<ActeCatalogue | null>(null);
  protected readonly enCours = signal(false);
  protected readonly message = signal<string | null>(null);
  protected readonly erreur = signal<string | null>(null);

  protected readonly formulaire: FormulaireActeOublie = new FormGroup({
    code: new FormControl('', { nonNullable: true, validators: Validators.required }),
    numeroDent: new FormControl('', { nonNullable: true }),
    faces: new FormGroup(
      Object.fromEntries(
        FACES.map((face) => [face, new FormControl(false, { nonNullable: true })]),
      ) as Record<Face, FormControl<boolean>>,
    ),
    motif: new FormControl('', {
      nonNullable: true,
      validators: [
        Validators.required,
        (controle: AbstractControl<string>): ValidationErrors | null =>
          controle.value.trim().length < 3 ? { court: true } : null,
        Validators.maxLength(300),
      ],
    }),
  });

  ngOnInit(): void {
    void this.verifierOuverture();
  }

  private async verifierOuverture(): Promise<void> {
    try {
      this.ouverture.set(
        await firstValueFrom(
          this.http.get<OuvertureAjout>(
            `${urlRendezVous(this.patientId(), this.rendezVousId())}/ajout-acte`,
          ),
        ),
      );
    } catch {
      // Sans réponse, le bouton n'est pas proposé : l'écran reste utilisable.
      this.ouverture.set(null);
    }
  }

  protected async ouvrir(): Promise<void> {
    this.message.set(null);
    this.erreur.set(null);
    this.formulaire.reset();
    this.acteChoisi.set(null);
    this.formulaireOuvert.set(true);
    if (this.actesCatalogue().length === 0) {
      try {
        const actes = await firstValueFrom(this.catalogue.actes());
        this.actesCatalogue.set(actes.filter((acte) => acte.actif));
      } catch (erreur) {
        this.erreur.set(messageErreur(erreur, 'Le catalogue des actes n’a pas pu être chargé.'));
      }
    }
  }

  protected fermer(): void {
    this.formulaireOuvert.set(false);
  }

  protected choisirActe(): void {
    const code = this.formulaire.controls.code.value;
    const choisi = this.actesCatalogue().find((acte) => acte.code === code) ?? null;
    this.acteChoisi.set(choisi);
    const dent = this.formulaire.controls.numeroDent;
    dent.setValidators(
      choisi?.porteSurDent ? [Validators.required, Validators.pattern(NUMERO_FDI)] : [],
    );
    if (!choisi?.porteSurDent) {
      dent.reset();
      this.formulaire.controls.faces.reset();
    }
    dent.updateValueAndValidity();
  }

  protected async ajouter(): Promise<void> {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      focaliserPremierChampInvalide(
        this.element.nativeElement.querySelector<HTMLElement>('#formulaire-acte-oublie'),
      );
      return;
    }
    const { code, numeroDent, faces, motif } = this.formulaire.getRawValue();
    const porteSurDent = this.acteChoisi()?.porteSurDent ?? false;
    const saisie: SaisieActeOublie = {
      code,
      numeroDent: porteSurDent ? Number(numeroDent.trim()) : null,
      faces: porteSurDent ? FACES.filter((face) => faces[face]) : [],
      motif: motif.trim(),
    };
    this.enCours.set(true);
    this.erreur.set(null);
    try {
      const acte = await firstValueFrom(
        this.http.post<ActeRealise>(
          `${urlRendezVous(this.patientId(), this.rendezVousId())}/actes-oublies`,
          saisie,
        ),
      );
      this.formulaireOuvert.set(false);
      this.message.set(
        `Acte ${acte.code} ajouté. La facture complémentaire est émise dans un instant.`,
      );
      this.ajoute.emit(acte);
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'L’acte n’a pas pu être ajouté.'));
    } finally {
      this.enCours.set(false);
    }
  }

  /** Date et heure courtes, par exemple « 9 déc. à 17 h 30 ». */
  protected dateHeureCourte(instant: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      day: 'numeric',
      month: 'long',
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(instant));
  }
}
