import {
  Component,
  ElementRef,
  Injector,
  OnInit,
  afterNextRender,
  computed,
  inject,
  input,
  signal,
} from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { NgTemplateOutlet } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Observable, firstValueFrom } from 'rxjs';
import {
  AgendaService,
  LIBELLES_MOTIFS,
  LIBELLES_STATUTS,
  RendezVous,
  heure,
  jourCourt,
  jourDe,
  jourDuCabinet,
} from '../agenda/agenda.service';
import { champEnErreur, dateDuJour, focaliserPremierChampInvalide } from '../commun/formulaires';
import { FacturesPatient } from '../facturation/factures-patient';
import { SessionService, messageErreur } from '../identite/session';
import { ChampsIdentite, formulaireIdentite, saisieIdentite } from './champs-identite';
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
  initialesPatient,
  instantLisible,
  naissanceEtAge,
} from './patients.service';

/** Entrée médicale dont le retrait attend son motif. */
interface EntreeARetirer {
  readonly nature: 'antecedent' | 'allergie';
  readonly id: string;
  readonly libelle: string;
}

/** Formulaire d'ajout ouvert dans le dossier médical, un seul à la fois. */
type FormulaireMedical = 'allergie' | 'antecedent' | 'consentement';

/**
 * Fiche d'un patient. Le bloc médical n'est chargé que pour le dentiste et l'assistant : le
 * serveur le refuse de toute façon au secrétariat. Seul le dentiste voit les actions médicales.
 * L'identité s'affiche en lecture et ne passe en édition qu'à la demande. Les formulaires d'ajout
 * s'ouvrent dans leur section, le retrait et la révocation se confirment sur l'entrée concernée.
 */
@Component({
  selector: 'app-fiche-patient',
  imports: [ReactiveFormsModule, RouterLink, NgTemplateOutlet, ChampsIdentite, FacturesPatient],
  templateUrl: './fiche-patient.html',
})
export class FichePatientPage implements OnInit {
  private readonly patients = inject(PatientsService);
  private readonly agenda = inject(AgendaService);
  private readonly session = inject(SessionService);
  private readonly injector = inject(Injector);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Identifiant lu dans la route. */
  readonly id = input.required<string>();

  protected readonly dateLisible = dateLisible;
  protected readonly instantLisible = instantLisible;
  protected readonly naissanceEtAge = naissanceEtAge;
  protected readonly initialesPatient = initialesPatient;
  protected readonly enErreur = champEnErreur;
  protected readonly aujourdhui = dateDuJour();
  protected readonly libellesTypes = LIBELLES_TYPES;
  protected readonly libellesSeverites = LIBELLES_SEVERITES;
  protected readonly libellesObjets = LIBELLES_OBJETS;
  protected readonly types = Object.keys(LIBELLES_TYPES) as TypeAntecedent[];
  protected readonly severites = Object.keys(LIBELLES_SEVERITES) as Severite[];
  protected readonly objets = Object.keys(LIBELLES_OBJETS) as ObjetConsentement[];
  /** Suggestions de saisie, la substance reste libre. */
  protected readonly substancesCourantes = [
    'Amoxicilline',
    'Articaïne',
    'Aspirine',
    'Chlorhexidine',
    'Ibuprofène',
    'Iode',
    'Latex',
    'Lidocaïne',
    'Nickel',
    'Pénicilline',
  ];

  protected readonly heure = heure;
  protected readonly jourCourt = jourCourt;
  protected readonly jourDe = jourDe;

  protected readonly fiche = signal<FichePatient | null>(null);
  protected readonly rendezVous = signal<readonly RendezVous[] | null>(null);
  protected readonly dossier = signal<DossierMedical | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly confirmationArchivage = signal(false);
  protected readonly entreeARetirer = signal<EntreeARetirer | null>(null);
  protected readonly consentementARevoquer = signal<string | null>(null);
  protected readonly edition = signal(false);
  protected readonly formulaireOuvert = signal<FormulaireMedical | null>(null);

  private readonly role = computed(() => this.session.utilisateur()?.role);
  protected readonly lectureMedicale = computed(
    () => this.role() === 'DENTISTE' || this.role() === 'ASSISTANT',
  );
  protected readonly archive = computed(() => this.fiche()?.statut === 'ARCHIVE');
  /** Le dentiste et le secrétariat consultent les factures, l'assistant n'y a pas accès. */
  protected readonly lectureFactures = computed(
    () => this.role() === 'DENTISTE' || this.role() === 'SECRETAIRE',
  );
  protected readonly ecritureMedicale = computed(
    () => this.role() === 'DENTISTE' && !this.archive(),
  );
  protected readonly peutArchiver = computed(
    () => (this.role() === 'DENTISTE' || this.role() === 'SECRETAIRE') && !this.archive(),
  );
  /** Allergies en vigueur, rappelées en tête de fiche. */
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

  /** Rendez-vous d'aujourd'hui ou à venir, du plus proche au plus lointain. */
  protected readonly rendezVousAVenir = computed(() => {
    const aujourdhui = jourDuCabinet();
    return (this.rendezVous() ?? [])
      .filter((rdv) => jourDe(rdv.debutLocal) >= aujourdhui)
      .slice()
      .reverse();
  });
  /** Cinq derniers rendez-vous passés, du plus récent au plus ancien. */
  protected readonly rendezVousPasses = computed(() => {
    const aujourdhui = jourDuCabinet();
    return (this.rendezVous() ?? [])
      .filter((rdv) => jourDe(rdv.debutLocal) < aujourdhui)
      .slice(0, 5);
  });

  protected readonly identite = formulaireIdentite();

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
    dateSignature: new FormControl(dateDuJour(), {
      nonNullable: true,
      validators: [Validators.required],
    }),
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
      void this.chargerRendezVous();
      if (this.lectureMedicale()) {
        this.dossier.set(await firstValueFrom(this.patients.dossierMedical(this.id())));
      }
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'Le dossier n’a pas pu être chargé.'));
    }
  }

  protected libelleStatut(rdv: RendezVous): string {
    return LIBELLES_STATUTS[rdv.statut];
  }

  protected libelleMotif(rdv: RendezVous): string {
    return LIBELLES_MOTIFS[rdv.motif];
  }

  private async chargerRendezVous(): Promise<void> {
    try {
      this.rendezVous.set(await firstValueFrom(this.agenda.duPatient(this.id())));
    } catch {
      this.rendezVous.set(null);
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

  /** Lien d'appel : seuls les chiffres et le signe + sont gardés. */
  protected lienTelephone(telephone: string): string {
    return `tel:${telephone.replace(/[^0-9+]/g, '')}`;
  }

  protected ouvrirEdition(): void {
    this.edition.set(true);
    this.focaliser('#fiche-nom');
  }

  protected annulerEdition(): void {
    const fiche = this.fiche();
    if (fiche) {
      this.afficherFiche(fiche);
    }
    this.edition.set(false);
  }

  protected async enregistrerIdentite(): Promise<void> {
    const fiche = this.fiche();
    if (!fiche) {
      return;
    }
    if (this.identite.invalid) {
      this.identite.markAllAsTouched();
      this.signalerErreur('Corrigez les champs signalés pour enregistrer.');
      focaliserPremierChampInvalide(this.conteneur('#formulaire-identite'));
      return;
    }
    const modifiee = await this.executer(
      this.patients.modifier(fiche.id, saisieIdentite(this.identite), fiche.version),
      'Le dossier n’a pas pu être modifié.',
      'Identité et coordonnées enregistrées.',
    );
    if (modifiee) {
      this.afficherFiche(modifiee);
      this.edition.set(false);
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
      this.edition.set(false);
      this.formulaireOuvert.set(null);
    }
  }

  /** Ouvre ou referme un formulaire d'ajout du dossier médical, puis place le focus dedans. */
  protected basculerFormulaire(formulaire: FormulaireMedical, premierChamp: string): void {
    if (this.formulaireOuvert() === formulaire) {
      this.formulaireOuvert.set(null);
      return;
    }
    this.formulaireOuvert.set(formulaire);
    this.focaliser(premierChamp);
  }

  protected async ajouterAntecedent(): Promise<void> {
    if (this.antecedent.invalid) {
      this.antecedent.markAllAsTouched();
      focaliserPremierChampInvalide(this.conteneur('#formulaire-antecedent'));
      return;
    }
    const valeur = this.antecedent.getRawValue();
    const ajoute = await this.executerMedical(
      this.patients.ajouterAntecedent(
        this.id(),
        valeur.type,
        valeur.description.trim(),
        facultatif(valeur.dateSurvenue),
      ),
      'L’antécédent n’a pas pu être ajouté.',
      'Antécédent ajouté.',
    );
    if (ajoute) {
      this.antecedent.reset({ type: 'MEDICAL' });
      this.formulaireOuvert.set(null);
    }
  }

  protected async ajouterAllergie(): Promise<void> {
    if (this.allergie.invalid) {
      this.allergie.markAllAsTouched();
      focaliserPremierChampInvalide(this.conteneur('#formulaire-allergie'));
      return;
    }
    const valeur = this.allergie.getRawValue();
    const ajoutee = await this.executerMedical(
      this.patients.ajouterAllergie(this.id(), valeur.substance.trim(), valeur.severite),
      'L’allergie n’a pas pu être ajoutée.',
      'Allergie ajoutée.',
    );
    if (ajoutee) {
      this.allergie.reset({ severite: 'MODEREE' });
      this.formulaireOuvert.set(null);
    }
  }

  protected async enregistrerConsentement(): Promise<void> {
    if (this.consentement.invalid) {
      this.consentement.markAllAsTouched();
      focaliserPremierChampInvalide(this.conteneur('#formulaire-consentement'));
      return;
    }
    const valeur = this.consentement.getRawValue();
    const enregistre = await this.executerMedical(
      this.patients.enregistrerConsentement(this.id(), valeur.objet, valeur.dateSignature),
      'Le consentement n’a pas pu être enregistré.',
      'Consentement enregistré.',
    );
    if (enregistre) {
      this.consentement.reset({ objet: 'SOINS_CONSERVATEURS', dateSignature: dateDuJour() });
      this.formulaireOuvert.set(null);
    }
  }

  protected async revoquerConsentement(id: string): Promise<void> {
    const revoque = await this.executerMedical(
      this.patients.revoquerConsentement(this.id(), id),
      'Le consentement n’a pas pu être révoqué.',
      'Consentement révoqué.',
    );
    if (revoque) {
      this.consentementARevoquer.set(null);
    }
  }

  protected preparerRetrait(entree: EntreeARetirer): void {
    this.retrait.reset();
    this.entreeARetirer.set(entree);
    this.focaliser('#motif-retrait');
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
      focaliserPremierChampInvalide(this.conteneur('#formulaire-retrait'));
      return;
    }
    const motif = this.retrait.getRawValue().motif.trim();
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

  private conteneur(selecteur: string): HTMLElement | null {
    return this.element.nativeElement.querySelector<HTMLElement>(selecteur);
  }

  /** Place le focus sur un élément dès qu'il est affiché. */
  private focaliser(selecteur: string): void {
    afterNextRender(() => this.conteneur(selecteur)?.focus(), { injector: this.injector });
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
