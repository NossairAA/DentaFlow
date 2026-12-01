import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, firstValueFrom } from 'rxjs';
import { SessionService, messageErreur } from '../identite/session';
import {
  DossierMedical,
  FichePatient,
  LIBELLES_OBJETS,
  LIBELLES_SEVERITES,
  LIBELLES_TYPES,
  ObjetConsentement,
  PatientsService,
  Severite,
  TypeAntecedent,
  dateLisible,
  facultatif,
  instantLisible,
} from './patients.service';

/** Entrée médicale dont le retrait attend son motif. */
interface EntreeARetirer {
  readonly nature: 'antecedent' | 'allergie';
  readonly id: string;
  readonly libelle: string;
}

/**
 * Fiche d'un patient. Le bloc médical n'est chargé que pour le dentiste et l'assistant : le
 * serveur le refuse de toute façon au secrétariat. Seul le dentiste voit les actions médicales.
 */
@Component({
  selector: 'app-fiche-patient',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './fiche-patient.html',
})
export class FichePatientPage implements OnInit {
  private readonly patients = inject(PatientsService);
  private readonly session = inject(SessionService);

  /** Identifiant lu dans la route. */
  readonly id = input.required<string>();

  protected readonly dateLisible = dateLisible;
  protected readonly instantLisible = instantLisible;
  protected readonly libellesTypes = LIBELLES_TYPES;
  protected readonly libellesSeverites = LIBELLES_SEVERITES;
  protected readonly libellesObjets = LIBELLES_OBJETS;
  protected readonly types = Object.keys(LIBELLES_TYPES) as TypeAntecedent[];
  protected readonly severites = Object.keys(LIBELLES_SEVERITES) as Severite[];
  protected readonly objets = Object.keys(LIBELLES_OBJETS) as ObjetConsentement[];

  protected readonly fiche = signal<FichePatient | null>(null);
  protected readonly dossier = signal<DossierMedical | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly confirmationArchivage = signal(false);
  protected readonly entreeARetirer = signal<EntreeARetirer | null>(null);

  private readonly role = computed(() => this.session.utilisateur()?.role);
  protected readonly lectureMedicale = computed(
    () => this.role() === 'DENTISTE' || this.role() === 'ASSISTANT',
  );
  protected readonly archive = computed(() => this.fiche()?.statut === 'ARCHIVE');
  protected readonly ecritureMedicale = computed(
    () => this.role() === 'DENTISTE' && !this.archive(),
  );
  protected readonly peutArchiver = computed(
    () => (this.role() === 'DENTISTE' || this.role() === 'SECRETAIRE') && !this.archive(),
  );

  protected readonly identite = new FormGroup({
    nom: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100)],
    }),
    prenom: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100)],
    }),
    dateNaissance: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    telephone: new FormControl('', {
      nonNullable: true,
      validators: [Validators.maxLength(20), Validators.pattern(/^[0-9 +().-]*$/)],
    }),
    courriel: new FormControl('', {
      nonNullable: true,
      validators: [Validators.email, Validators.maxLength(254)],
    }),
    adresse: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(300)] }),
  });

  protected readonly antecedent = new FormGroup({
    type: new FormControl<TypeAntecedent>('MEDICAL', { nonNullable: true }),
    description: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(500)],
    }),
    dateSurvenue: new FormControl('', { nonNullable: true }),
  });

  protected readonly allergie = new FormGroup({
    substance: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100)],
    }),
    severite: new FormControl<Severite>('MODEREE', { nonNullable: true }),
  });

  protected readonly consentement = new FormGroup({
    objet: new FormControl<ObjetConsentement>('SOINS_CONSERVATEURS', { nonNullable: true }),
    dateSignature: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });

  protected readonly retrait = new FormGroup({
    motif: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(200)],
    }),
  });

  /** Appelé par Angular quand l'identifiant de la route est connu. */
  ngOnInit(): void {
    void this.charger();
  }

  private async charger(): Promise<void> {
    try {
      const fiche = await firstValueFrom(this.patients.consulter(this.id()));
      this.afficherFiche(fiche);
      if (this.lectureMedicale()) {
        this.dossier.set(await firstValueFrom(this.patients.dossierMedical(this.id())));
      }
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'Le dossier n’a pas pu être chargé.'));
    }
  }

  private afficherFiche(fiche: FichePatient): void {
    this.fiche.set(fiche);
    this.identite.reset({
      nom: fiche.nom,
      prenom: fiche.prenom,
      dateNaissance: fiche.dateNaissance,
      telephone: fiche.telephone ?? '',
      courriel: fiche.courriel ?? '',
      adresse: fiche.adresse ?? '',
    });
    if (fiche.statut === 'ARCHIVE') {
      this.identite.disable();
    }
  }

  protected async enregistrerIdentite(): Promise<void> {
    const fiche = this.fiche();
    if (!fiche) {
      return;
    }
    if (this.identite.invalid) {
      this.identite.markAllAsTouched();
      this.signalerErreur(
        'Vérifiez le formulaire : nom, prénom et date de naissance obligatoires, téléphone en chiffres, courriel valide.',
      );
      return;
    }
    const valeur = this.identite.getRawValue();
    const modifiee = await this.executer(
      this.patients.modifier(
        fiche.id,
        {
          nom: valeur.nom,
          prenom: valeur.prenom,
          dateNaissance: valeur.dateNaissance,
          telephone: facultatif(valeur.telephone),
          courriel: facultatif(valeur.courriel),
          adresse: facultatif(valeur.adresse),
        },
        fiche.version,
      ),
      'Le dossier n’a pas pu être modifié.',
      'Identité et coordonnées enregistrées.',
    );
    if (modifiee) {
      this.afficherFiche(modifiee);
    }
  }

  protected async archiver(): Promise<void> {
    const archivee = await this.executer(
      this.patients.archiver(this.id()),
      'Le dossier n’a pas pu être archivé.',
      'Dossier archivé. Il est désormais en lecture seule.',
    );
    this.confirmationArchivage.set(false);
    if (archivee) {
      this.afficherFiche(archivee);
    }
  }

  protected async ajouterAntecedent(): Promise<void> {
    if (this.antecedent.invalid) {
      this.antecedent.markAllAsTouched();
      this.signalerErreur(
        'La description de l’antécédent est obligatoire, 500 caractères au plus.',
      );
      return;
    }
    const valeur = this.antecedent.getRawValue();
    const ajoute = await this.executerMedical(
      this.patients.ajouterAntecedent(
        this.id(),
        valeur.type,
        valeur.description,
        facultatif(valeur.dateSurvenue),
      ),
      'L’antécédent n’a pas pu être ajouté.',
      'Antécédent ajouté.',
    );
    if (ajoute) {
      this.antecedent.reset({ type: 'MEDICAL' });
    }
  }

  protected async ajouterAllergie(): Promise<void> {
    if (this.allergie.invalid) {
      this.allergie.markAllAsTouched();
      this.signalerErreur('La substance est obligatoire, 100 caractères au plus.');
      return;
    }
    const valeur = this.allergie.getRawValue();
    const ajoutee = await this.executerMedical(
      this.patients.ajouterAllergie(this.id(), valeur.substance, valeur.severite),
      'L’allergie n’a pas pu être ajoutée.',
      'Allergie ajoutée.',
    );
    if (ajoutee) {
      this.allergie.reset({ severite: 'MODEREE' });
    }
  }

  protected async enregistrerConsentement(): Promise<void> {
    if (this.consentement.invalid) {
      this.consentement.markAllAsTouched();
      this.signalerErreur('La date de signature est obligatoire.');
      return;
    }
    const valeur = this.consentement.getRawValue();
    const enregistre = await this.executerMedical(
      this.patients.enregistrerConsentement(this.id(), valeur.objet, valeur.dateSignature),
      'Le consentement n’a pas pu être enregistré.',
      'Consentement enregistré.',
    );
    if (enregistre) {
      this.consentement.reset({ objet: 'SOINS_CONSERVATEURS' });
    }
  }

  protected revoquerConsentement(id: string): void {
    void this.executerMedical(
      this.patients.revoquerConsentement(this.id(), id),
      'Le consentement n’a pas pu être révoqué.',
      'Consentement révoqué.',
    );
  }

  protected preparerRetrait(entree: EntreeARetirer): void {
    this.retrait.reset();
    this.entreeARetirer.set(entree);
  }

  protected annulerRetrait(): void {
    this.entreeARetirer.set(null);
  }

  protected async retirer(): Promise<void> {
    const entree = this.entreeARetirer();
    if (!entree) {
      return;
    }
    if (this.retrait.invalid) {
      this.retrait.markAllAsTouched();
      this.signalerErreur('Le motif du retrait est obligatoire, 200 caractères au plus.');
      return;
    }
    const motif = this.retrait.getRawValue().motif;
    const action: Observable<unknown> =
      entree.nature === 'antecedent'
        ? this.patients.retirerAntecedent(this.id(), entree.id, motif)
        : this.patients.retirerAllergie(this.id(), entree.id, motif);
    const retire = await this.executerMedical(
      action,
      'L’entrée n’a pas pu être retirée.',
      `${entree.libelle} retiré du dossier. L’entrée reste visible avec son motif.`,
    );
    if (retire) {
      this.entreeARetirer.set(null);
    }
  }

  private signalerErreur(message: string): void {
    this.message.set(null);
    this.erreur.set(message);
  }

  /** Exécute une action, puis recharge le dossier médical. */
  private async executerMedical<T>(
    action: Observable<T>,
    echec: string,
    succes: string,
  ): Promise<T | null> {
    const resultat = await this.executer(action, echec, succes);
    if (resultat) {
      try {
        this.dossier.set(await firstValueFrom(this.patients.dossierMedical(this.id())));
      } catch (erreur) {
        this.signalerErreur(messageErreur(erreur, 'Le dossier médical n’a pas pu être rechargé.'));
      }
    }
    return resultat;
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
      return resultat;
    } catch (erreur) {
      this.signalerErreur(messageErreur(erreur, echec));
      return null;
    } finally {
      this.enCours.set(false);
    }
  }
}
