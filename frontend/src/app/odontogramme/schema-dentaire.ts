import { Component, ElementRef, OnInit, computed, inject, input, signal } from '@angular/core';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Observable, firstValueFrom } from 'rxjs';
import { ActeCatalogue, CatalogueService, euros } from '../catalogue/catalogue.service';
import { champEnErreur, focaliserPremierChampInvalide } from '../commun/formulaires';
import { SessionService, messageErreur } from '../identite/session';
import {
  DossierMedical,
  LIBELLES_SEVERITES,
  PatientsService,
  dateLisible,
  instantLisible,
  naissanceEtAge,
} from '../patients/patients.service';
import {
  ABREVIATIONS_ETATS,
  ActeRealise,
  Constat,
  DENTURE_PERMANENTE,
  DENTURE_TEMPORAIRE,
  EtatDentaire,
  Face,
  LIBELLES_ETATS,
  LIBELLES_FACES,
  LIBELLES_STATUTS_CONSTAT,
  SchemaDentaire,
  SchemaDentaireService,
  nomDent,
} from './schema-dentaire.service';
import { dessinDent } from './dents';

type Denture = 'PERMANENTE' | 'TEMPORAIRE';

const FACES = Object.keys(LIBELLES_FACES) as Face[];

/** Numéro FDI : 11 à 48 pour la denture permanente, 51 à 85 pour la denture temporaire. */
export function numeroFdiValide(numero: number): boolean {
  const quadrant = Math.floor(numero / 10);
  const position = numero % 10;
  return (
    Number.isInteger(numero) &&
    ((quadrant >= 1 && quadrant <= 4 && position >= 1 && position <= 8) ||
      (quadrant >= 5 && quadrant <= 8 && position >= 1 && position <= 5))
  );
}

const TITRES_QUADRANTS: Readonly<Record<number, string>> = {
  1: 'Quadrant 1, haut droit',
  2: 'Quadrant 2, haut gauche',
  3: 'Quadrant 3, bas gauche',
  4: 'Quadrant 4, bas droit',
  5: 'Quadrant 5, haut droit temporaire',
  6: 'Quadrant 6, haut gauche temporaire',
  7: 'Quadrant 7, bas gauche temporaire',
  8: 'Quadrant 8, bas droit temporaire',
};

interface QuadrantAffiche {
  readonly numero: number;
  readonly titre: string;
  readonly dents: readonly number[];
}

interface ArcadeAffichee {
  readonly id: 'maxillaire' | 'mandibule';
  readonly titre: string;
  readonly quadrants: readonly QuadrantAffiche[];
}

/** Sépare une arcade en ses deux quadrants : droite du patient à gauche de l'écran. */
function quadrants(arcade: readonly number[]): QuadrantAffiche[] {
  const moitie = arcade.length / 2;
  return [arcade.slice(0, moitie), arcade.slice(moitie)].map((dents) => {
    const numero = Math.floor(dents[0] / 10);
    return { numero, titre: TITRES_QUADRANTS[numero], dents };
  });
}

type FormulaireActe = FormGroup<{
  code: FormControl<string>;
  numeroDent: FormControl<string>;
  faces: FormGroup<Record<Face, FormControl<boolean>>>;
}>;

/**
 * Schéma dentaire d'un patient : odontogramme en notation FDI, constats d'état et actes réalisés.
 *
 * <p>Le dentiste et l'assistant lisent le schéma et saisissent des constats. Celui de l'assistant
 * attend la validation d'un dentiste. Le praticien du rendez-vous EN_COURS enregistre les actes, au
 * tarif du catalogue du jour, et annule les siens tant que le rendez-vous n'est pas terminé.
 */
@Component({
  selector: 'app-schema-dentaire',
  imports: [ReactiveFormsModule, RouterLink, NgTemplateOutlet],
  templateUrl: './schema-dentaire.html',
})
export class SchemaDentairePage implements OnInit {
  private readonly schemas = inject(SchemaDentaireService);
  private readonly patients = inject(PatientsService);
  private readonly catalogue = inject(CatalogueService);
  private readonly session = inject(SessionService);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Identifiant du patient, lu dans la route. */
  readonly id = input.required<string>();

  protected readonly enErreur = champEnErreur;
  protected readonly euros = euros;
  protected readonly dateLisible = dateLisible;
  protected readonly instantLisible = instantLisible;
  protected readonly naissanceEtAge = naissanceEtAge;
  protected readonly libellesEtats = LIBELLES_ETATS;
  protected readonly abreviations = ABREVIATIONS_ETATS;
  protected readonly libellesStatuts = LIBELLES_STATUTS_CONSTAT;
  protected readonly libellesFaces = LIBELLES_FACES;
  protected readonly etatsPossibles = Object.keys(LIBELLES_ETATS) as EtatDentaire[];
  protected readonly faces = FACES;
  protected readonly dessin = dessinDent;
  /** Dent type des témoins de la légende : une première molaire supérieure. */
  protected readonly dessinLegende = dessinDent(16);

  protected readonly schema = signal<SchemaDentaire | null>(null);
  protected readonly dossier = signal<DossierMedical | null>(null);
  protected readonly actesCatalogue = signal<readonly ActeCatalogue[]>([]);
  protected readonly denture = signal<Denture>('PERMANENTE');
  protected readonly dentSelectionnee = signal<number | null>(null);
  protected readonly constatARejeter = signal<string | null>(null);
  protected readonly acteAAnnuler = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);

  private readonly utilisateur = computed(() => this.session.utilisateur());
  protected readonly estDentiste = computed(() => this.utilisateur()?.role === 'DENTISTE');
  protected readonly archive = computed(() => this.schema()?.archive ?? false);
  protected readonly peutSaisirConstat = computed(() => !!this.schema() && !this.archive());
  protected readonly peutTraiterConstat = computed(() => this.estDentiste() && !this.archive());
  protected readonly seance = computed(() => this.schema()?.seanceEnCours ?? null);
  protected readonly peutEnregistrerActes = computed(
    () => this.estDentiste() && !this.archive() && !!this.seance()?.praticienConnecte,
  );

  protected readonly arcades = computed(() =>
    this.denture() === 'PERMANENTE' ? DENTURE_PERMANENTE : DENTURE_TEMPORAIRE,
  );
  protected readonly arcadesAffichees = computed<ArcadeAffichee[]>(() => [
    { id: 'maxillaire', titre: 'Maxillaire', quadrants: quadrants(this.arcades().haut) },
    { id: 'mandibule', titre: 'Mandibule', quadrants: quadrants(this.arcades().bas) },
  ]);
  private readonly etats = computed(
    () => new Map((this.schema()?.dents ?? []).map((dent) => [dent.numero, dent.etat])),
  );
  protected readonly constatsAValider = computed(
    () => this.schema()?.constats.filter((constat) => constat.statut === 'A_VALIDER') ?? [],
  );
  protected readonly constatsDeLaDent = computed(() =>
    (this.schema()?.constats ?? []).filter(
      (constat) => constat.numeroDent === this.dentSelectionnee(),
    ),
  );
  protected readonly actesDeLaDent = computed(() =>
    (this.schema()?.actes ?? []).filter((acte) => acte.numeroDent === this.dentSelectionnee()),
  );
  protected readonly allergiesActives = computed(
    () => this.dossier()?.allergies.filter((allergie) => !allergie.retrait) ?? [],
  );
  protected readonly resumeAllergies = computed(() =>
    this.allergiesActives()
      .map(
        (allergie) =>
          `${allergie.substance} (${LIBELLES_SEVERITES[allergie.severite].toLowerCase()})`,
      )
      .join(', '),
  );
  private readonly consentementActif = computed(
    () => this.dossier()?.consentements.some((consentement) => !consentement.revoqueLe) ?? false,
  );

  protected readonly constat = new FormGroup({
    etat: new FormControl<EtatDentaire | ''>('', {
      nonNullable: true,
      validators: [Validators.required],
    }),
    commentaire: new FormControl('', {
      nonNullable: true,
      validators: [Validators.maxLength(300)],
    }),
  });

  protected readonly acte: FormulaireActe = new FormGroup(
    {
      code: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
      numeroDent: new FormControl('', { nonNullable: true }),
      faces: new FormGroup(
        Object.fromEntries(
          FACES.map((face) => [face, new FormControl(false, { nonNullable: true })]),
        ) as Record<Face, FormControl<boolean>>,
      ),
    },
    { validators: (groupe) => this.controlerDent(groupe) },
  );

  protected readonly motif = new FormGroup({
    motif: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(3), Validators.maxLength(300)],
    }),
  });

  /** Acte du catalogue choisi dans le formulaire, pour savoir s'il porte sur une dent. */
  protected readonly acteChoisi = signal<ActeCatalogue | null>(null);
  protected readonly avertissementConsentement = computed(
    () => !!this.acteChoisi()?.invasif && !!this.dossier() && !this.consentementActif(),
  );

  constructor() {
    this.acte.controls.code.valueChanges.subscribe((code) => {
      const choisi = this.actesCatalogue().find((acte) => acte.code === code) ?? null;
      this.acteChoisi.set(choisi);
      if (choisi && !choisi.porteSurDent) {
        this.acte.controls.numeroDent.setValue('');
        this.acte.controls.faces.reset();
      } else if (choisi && !this.acte.controls.numeroDent.value && this.dentSelectionnee()) {
        this.acte.controls.numeroDent.setValue(String(this.dentSelectionnee()));
      }
      this.acte.updateValueAndValidity();
    });
  }

  async ngOnInit(): Promise<void> {
    await this.charger();
    try {
      this.dossier.set(await firstValueFrom(this.patients.dossierMedical(this.id())));
    } catch {
      // Le rappel des allergies et l'avertissement de consentement sont alors absents.
    }
  }

  protected etatDe(numero: number): EtatDentaire | null {
    return this.etats().get(numero) ?? null;
  }

  protected libelleDent(numero: number): string {
    const etat = this.etatDe(numero);
    // L'abréviation visible fait partie du nom accessible (WCAG 2.5.3).
    return etat
      ? `${nomDent(numero)}, ${LIBELLES_ETATS[etat].toLowerCase()} (${ABREVIATIONS_ETATS[etat]})`
      : `${nomDent(numero)}, état non renseigné`;
  }

  /** « Première molaire inférieure gauche » pour la dent 36. */
  protected descriptionDent(numero: number): string {
    const nom = nomDent(numero).split(' : ')[1];
    return nom.charAt(0).toUpperCase() + nom.slice(1);
  }

  protected choisirDenture(denture: Denture): void {
    this.denture.set(denture);
  }

  protected selectionner(numero: number): void {
    const deja = this.dentSelectionnee() === numero;
    this.dentSelectionnee.set(deja ? null : numero);
    this.constat.reset();
    if (!deja && (this.acteChoisi()?.porteSurDent ?? true)) {
      this.acte.controls.numeroDent.setValue(String(numero));
    }
  }

  protected fermerDent(): void {
    this.dentSelectionnee.set(null);
  }

  protected facesDe(acte: ActeRealise): string {
    return acte.faces ? acte.faces.split('').join(', ') : '';
  }

  /** Le praticien annule ses actes tant que leur rendez-vous est en cours. */
  protected peutAnnuler(acte: ActeRealise): boolean {
    return (
      this.peutEnregistrerActes() &&
      acte.nature === 'REALISE' &&
      !acte.annule &&
      acte.auteurId === this.utilisateur()?.id &&
      acte.rendezVousId === this.seance()?.rendezVousId
    );
  }

  protected async saisirConstat(): Promise<void> {
    const dent = this.dentSelectionnee();
    if (dent === null) {
      return;
    }
    if (this.constat.invalid) {
      this.constat.markAllAsTouched();
      focaliserPremierChampInvalide(this.conteneur('#formulaire-constat'));
      return;
    }
    const { etat, commentaire } = this.constat.getRawValue();
    const enregistre = await this.executer(
      this.schemas.saisirConstat(this.id(), dent, etat as EtatDentaire, commentaire),
      'Le constat n’a pas pu être enregistré.',
      this.estDentiste()
        ? 'Constat enregistré. L’état de la dent est à jour.'
        : 'Constat enregistré. Il sera pris en compte après validation par un dentiste.',
    );
    if (enregistre) {
      this.constat.reset();
    }
  }

  protected async validerConstat(constat: Constat): Promise<void> {
    await this.executer(
      this.schemas.validerConstat(this.id(), constat.id),
      'Le constat n’a pas pu être validé.',
      `Constat de la dent ${constat.numeroDent} validé.`,
    );
  }

  protected ouvrirRejet(constat: Constat): void {
    this.acteAAnnuler.set(null);
    this.motif.reset();
    this.constatARejeter.set(constat.id);
  }

  protected ouvrirAnnulation(acte: ActeRealise): void {
    this.constatARejeter.set(null);
    this.motif.reset();
    this.acteAAnnuler.set(acte.id);
  }

  protected fermerMotif(): void {
    this.constatARejeter.set(null);
    this.acteAAnnuler.set(null);
  }

  protected async confirmerMotif(): Promise<void> {
    if (this.motif.invalid) {
      this.motif.markAllAsTouched();
      focaliserPremierChampInvalide(this.conteneur('#formulaire-motif'));
      return;
    }
    const { motif } = this.motif.getRawValue();
    const constat = this.constatARejeter();
    const acte = this.acteAAnnuler();
    const resultat = constat
      ? await this.executer(
          this.schemas.rejeterConstat(this.id(), constat, motif),
          'Le constat n’a pas pu être rejeté.',
          'Constat rejeté.',
        )
      : acte
        ? await this.executer(
            this.schemas.annulerActe(this.id(), acte, motif),
            'L’acte n’a pas pu être annulé.',
            'Acte annulé. L’annulation reste visible dans l’historique.',
          )
        : null;
    if (resultat) {
      this.fermerMotif();
    }
  }

  protected async enregistrerActe(): Promise<void> {
    const seance = this.seance();
    if (!seance) {
      return;
    }
    if (this.acte.invalid) {
      this.acte.markAllAsTouched();
      focaliserPremierChampInvalide(this.conteneur('#formulaire-acte'));
      return;
    }
    const { code, numeroDent, faces } = this.acte.getRawValue();
    const enregistre = await this.executer(
      this.schemas.enregistrerActe(this.id(), {
        rendezVousId: seance.rendezVousId,
        code,
        numeroDent: numeroDent ? Number(numeroDent) : null,
        faces: FACES.filter((face) => faces[face]),
      }),
      'L’acte n’a pas pu être enregistré.',
      'Acte enregistré au tarif du jour.',
    );
    if (enregistre) {
      this.acte.reset();
    }
  }

  private controlerDent(groupe: AbstractControl): ValidationErrors | null {
    const formulaire = groupe as FormulaireActe;
    const choisi = this.actesCatalogue?.().find(
      (acte) => acte.code === formulaire.controls.code.value,
    );
    const saisie = formulaire.controls.numeroDent.value.trim();
    if (!choisi?.porteSurDent) {
      return null;
    }
    if (!saisie) {
      return { dentObligatoire: true };
    }
    return numeroFdiValide(Number(saisie)) ? null : { dentInvalide: true };
  }

  private async charger(): Promise<void> {
    try {
      this.schema.set(await firstValueFrom(this.schemas.schema(this.id())));
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'Le schéma dentaire n’a pas pu être chargé.'));
      return;
    }
    if (this.peutEnregistrerActes() && this.actesCatalogue().length === 0) {
      try {
        const actes = await firstValueFrom(this.catalogue.actes());
        this.actesCatalogue.set(actes.filter((acte) => acte.actif && acte.tarifEnVigueur));
      } catch (erreur) {
        this.erreur.set(messageErreur(erreur, 'Le catalogue des actes n’a pas pu être chargé.'));
      }
    }
  }

  private conteneur(selecteur: string): HTMLElement | null {
    return this.element.nativeElement.querySelector<HTMLElement>(selecteur);
  }

  private async executer<T>(
    action: Observable<T>,
    echec: string,
    succes: string,
  ): Promise<T | null> {
    this.enCours.set(true);
    this.erreur.set(null);
    this.message.set(null);
    try {
      const resultat = await firstValueFrom(action);
      this.message.set(succes);
      await this.charger();
      return resultat;
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, echec));
      return null;
    } finally {
      this.enCours.set(false);
    }
  }
}
