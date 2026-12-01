import {
  Component,
  ElementRef,
  Injector,
  OnInit,
  afterNextRender,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { EMPTY, Observable, catchError, debounceTime, firstValueFrom, switchMap } from 'rxjs';
import { champEnErreur, focaliserPremierChampInvalide } from '../commun/formulaires';
import { SessionService, messageErreur } from '../identite/session';
import { LignePatient, PatientsService } from '../patients/patients.service';
import {
  AgendaJour,
  AgendaService,
  CauseAnnulation,
  DUREES,
  Fauteuil,
  LIBELLES_CAUSES,
  LIBELLES_MOTIFS,
  LIBELLES_SPECIALITES,
  LIBELLES_STATUTS,
  MotifRendezVous,
  PatientCourt,
  Praticien,
  RendezVous,
  SaisieCreneau,
  Transition,
  decalerJour,
  dureeLisible,
  heure,
  jourDe,
  jourDuCabinet,
  jourLisible,
  libereLeCreneau,
} from './agenda.service';

const JOUR_ISO = /^\d{4}-\d{2}-\d{2}$/;
const DELAI_RECHERCHE_MS = 300;
const LONGUEUR_MINIMALE_RECHERCHE = 2;

/** Heures de début proposées, au quart d'heure. Le serveur vérifie les horaires du cabinet. */
const HEURES = Array.from({ length: (19 - 8) * 4 }, (_, indice) => {
  const minutes = 8 * 60 + indice * 15;
  return `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
});

/** Colonne de la journée : un praticien et ses rendez-vous, triés par heure. */
interface Colonne {
  readonly praticien: Praticien;
  readonly rendezVous: readonly RendezVous[];
}

/** Action ouverte sur un rendez-vous, une seule à la fois. */
interface ActionOuverte {
  readonly id: string;
  readonly type: 'deplacement' | 'annulation';
}

function formulaireCreneau() {
  return new FormGroup({
    praticienId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    fauteuilId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    date: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    heure: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    dureeMinutes: new FormControl(30, { nonNullable: true }),
    motif: new FormControl<MotifRendezVous>('CONSULTATION', { nonNullable: true }),
  });
}

type FormulaireCreneau = ReturnType<typeof formulaireCreneau>;

function saisieCreneau(formulaire: FormulaireCreneau): SaisieCreneau {
  const valeur = formulaire.getRawValue();
  return {
    praticienId: valeur.praticienId,
    fauteuilId: valeur.fauteuilId,
    debut: `${valeur.date}T${valeur.heure}`,
    dureeMinutes: Number(valeur.dureeMinutes),
    motif: valeur.motif,
  };
}

/**
 * Agenda d'un jour du cabinet : une colonne par praticien, rendez-vous triés par heure. La prise de
 * rendez-vous s'ouvre à la demande. Le chevauchement est refusé par le serveur, qui indique la
 * ressource occupée. Les actions affichées dépendent du statut et du rôle, le serveur les contrôle.
 */
@Component({
  selector: 'app-agenda',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './agenda.html',
})
export class Agenda implements OnInit {
  private readonly agenda = inject(AgendaService);
  private readonly patients = inject(PatientsService);
  private readonly session = inject(SessionService);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Jour affiché, lu dans l'adresse (`?jour=AAAA-MM-JJ`). Aujourd'hui par défaut. */
  readonly jour = input<string>();
  /** Patient à présélectionner, lu dans l'adresse (`?patient=`), depuis sa fiche. */
  readonly patient = input<string>();

  protected readonly heure = heure;
  protected readonly dureeLisible = dureeLisible;
  protected readonly jourLisible = jourLisible;
  protected readonly enErreur = champEnErreur;
  protected readonly libereLeCreneau = libereLeCreneau;
  protected readonly libellesStatuts = LIBELLES_STATUTS;
  protected readonly libellesMotifs = LIBELLES_MOTIFS;
  protected readonly libellesCauses = LIBELLES_CAUSES;
  protected readonly libellesSpecialites = LIBELLES_SPECIALITES;
  protected readonly motifs = Object.keys(LIBELLES_MOTIFS) as MotifRendezVous[];
  protected readonly causes = Object.keys(LIBELLES_CAUSES) as CauseAnnulation[];
  protected readonly durees = DUREES;
  protected readonly heures = HEURES;
  protected readonly longueurMinimale = LONGUEUR_MINIMALE_RECHERCHE;

  protected readonly jourAffiche = computed(() => {
    const jour = this.jour();
    return jour && JOUR_ISO.test(jour) ? jour : jourDuCabinet();
  });
  protected readonly aujourdhui = signal(jourDuCabinet());

  protected readonly praticiens = signal<readonly Praticien[]>([]);
  protected readonly fauteuils = signal<readonly Fauteuil[]>([]);
  protected readonly journee = signal<AgendaJour | null>(null);
  protected readonly filtre = new FormControl('', { nonNullable: true });
  private readonly praticienFiltre = signal('');
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly enCours = signal(false);

  private readonly role = computed(() => this.session.utilisateur()?.role);
  protected readonly peutCommencer = computed(
    () => this.role() === 'DENTISTE' || this.role() === 'ASSISTANT',
  );
  protected readonly peutTerminer = computed(() => this.role() === 'DENTISTE');

  protected readonly praticiensActifs = computed(() => this.praticiens().filter((p) => p.actif));
  protected readonly fauteuilsActifs = computed(() => this.fauteuils().filter((f) => f.actif));

  /** Praticiens actifs, et inactifs s'ils ont encore un rendez-vous ce jour-là. */
  protected readonly colonnes = computed<readonly Colonne[]>(() => {
    const rendezVous = this.journee()?.rendezVous ?? [];
    const filtre = this.praticienFiltre();
    return this.praticiens()
      .filter((praticien) => !filtre || praticien.id === filtre)
      .map((praticien) => ({
        praticien,
        rendezVous: rendezVous.filter((rdv) => rdv.praticienId === praticien.id),
      }))
      .filter((colonne) => colonne.praticien.actif || colonne.rendezVous.length > 0);
  });

  protected readonly nombreActifs = computed(
    () =>
      (this.journee()?.rendezVous ?? []).filter(
        (rdv) =>
          !libereLeCreneau(rdv.statut) &&
          (!this.praticienFiltre() || rdv.praticienId === this.praticienFiltre()),
      ).length,
  );

  // Prise de rendez-vous
  protected readonly creationOuverte = signal(false);
  protected readonly patientChoisi = signal<PatientCourt | null>(null);
  protected readonly resultats = signal<readonly LignePatient[] | null>(null);
  protected readonly erreurCreation = signal<string | null>(null);
  protected readonly rechercheTropCourte = signal(false);
  protected readonly recherchePatient = new FormControl('', { nonNullable: true });
  protected readonly creation = formulaireCreneau();

  // Actions sur un rendez-vous
  protected readonly actionOuverte = signal<ActionOuverte | null>(null);
  protected readonly erreurAction = signal<string | null>(null);
  protected readonly deplacement = formulaireCreneau();
  protected readonly cause = new FormControl<CauseAnnulation>('PATIENT', { nonNullable: true });

  constructor() {
    effect(() => {
      const jour = this.jourAffiche();
      untracked(() => void this.chargerJournee(jour));
    });

    this.filtre.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((valeur) => this.praticienFiltre.set(valeur));

    this.recherchePatient.valueChanges
      .pipe(
        debounceTime(DELAI_RECHERCHE_MS),
        switchMap((texte) => {
          const nettoye = texte.trim();
          this.rechercheTropCourte.set(
            nettoye.length > 0 && nettoye.length < LONGUEUR_MINIMALE_RECHERCHE,
          );
          if (nettoye.length < LONGUEUR_MINIMALE_RECHERCHE) {
            this.resultats.set(null);
            return EMPTY;
          }
          return this.patients.rechercher(nettoye, false, 0, 8).pipe(
            catchError((erreur: unknown) => {
              this.erreurCreation.set(messageErreur(erreur, 'La recherche n’a pas abouti.'));
              return EMPTY;
            }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((page) => this.resultats.set(page.elements));
  }

  ngOnInit(): void {
    void this.chargerRessources();
    const patient = this.patient();
    if (patient) {
      void this.preselectionnerPatient(patient);
    }
  }

  private async chargerRessources(): Promise<void> {
    try {
      const [praticiens, fauteuils] = await Promise.all([
        firstValueFrom(this.agenda.praticiens()),
        firstValueFrom(this.agenda.fauteuils()),
      ]);
      this.praticiens.set(praticiens);
      this.fauteuils.set(fauteuils);
    } catch (erreur) {
      this.erreur.set(
        messageErreur(erreur, 'Les praticiens et fauteuils n’ont pas pu être chargés.'),
      );
    }
  }

  private async chargerJournee(jour: string): Promise<void> {
    this.chargement.set(true);
    this.erreur.set(null);
    try {
      this.journee.set(await firstValueFrom(this.agenda.jour(jour)));
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'L’agenda n’a pas pu être chargé.'));
    } finally {
      this.chargement.set(false);
    }
  }

  private async preselectionnerPatient(id: string): Promise<void> {
    try {
      const fiche = await firstValueFrom(this.patients.consulter(id));
      this.patientChoisi.set({ id: fiche.id, nom: fiche.nom, prenom: fiche.prenom });
      this.ouvrirCreation();
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'Le patient n’a pas pu être chargé.'));
    }
  }

  protected libelleFauteuil(id: string): string {
    return this.fauteuils().find((fauteuil) => fauteuil.id === id)?.libelle ?? 'Fauteuil inconnu';
  }

  protected aller(jour: string): void {
    void this.router.navigate([], {
      queryParams: { jour, patient: null },
      queryParamsHandling: 'merge',
    });
  }

  protected allerA(decalage: number): void {
    this.aller(decalerJour(this.jourAffiche(), decalage));
  }

  protected choisirJour(evenement: Event): void {
    const valeur = (evenement.target as HTMLInputElement).value;
    if (JOUR_ISO.test(valeur)) {
      this.aller(valeur);
    }
  }

  // Prise de rendez-vous

  protected ouvrirCreation(): void {
    this.creation.reset({
      praticienId: this.praticienFiltre() || (this.praticiensActifs()[0]?.id ?? ''),
      fauteuilId: this.fauteuilsActifs()[0]?.id ?? '',
      date: this.jourAffiche(),
      heure: '',
      dureeMinutes: 30,
      motif: 'CONSULTATION',
    });
    this.erreurCreation.set(null);
    this.creationOuverte.set(true);
    this.focaliser(this.patientChoisi() ? '#creation-heure' : '#creation-patient');
  }

  protected fermerCreation(): void {
    this.creationOuverte.set(false);
    this.patientChoisi.set(null);
    this.resultats.set(null);
    this.recherchePatient.setValue('', { emitEvent: false });
    this.erreurCreation.set(null);
  }

  protected choisirPatient(patient: LignePatient): void {
    this.patientChoisi.set({ id: patient.id, nom: patient.nom, prenom: patient.prenom });
    this.resultats.set(null);
    this.recherchePatient.setValue('', { emitEvent: false });
    this.focaliser('#creation-heure');
  }

  protected changerPatient(): void {
    this.patientChoisi.set(null);
    this.focaliser('#creation-patient');
  }

  protected async planifier(): Promise<void> {
    const patient = this.patientChoisi();
    if (!patient || this.creation.invalid) {
      this.creation.markAllAsTouched();
      this.erreurCreation.set(
        patient
          ? 'Corrigez les champs signalés pour prendre le rendez-vous.'
          : 'Choisissez d’abord le patient.',
      );
      focaliserPremierChampInvalide(this.conteneur('#formulaire-rendez-vous'));
      if (!patient) {
        this.focaliser('#creation-patient');
      }
      return;
    }
    this.enCours.set(true);
    this.erreurCreation.set(null);
    try {
      const rdv = await firstValueFrom(
        this.agenda.planifier(patient.id, saisieCreneau(this.creation)),
      );
      this.fermerCreation();
      this.message.set(
        `Rendez-vous pris pour ${patient.prenom} ${patient.nom} à ${heure(rdv.debutLocal)}.`,
      );
      if (jourDe(rdv.debutLocal) === this.jourAffiche()) {
        await this.chargerJournee(this.jourAffiche());
      } else {
        this.aller(jourDe(rdv.debutLocal));
      }
    } catch (erreur) {
      this.erreurCreation.set(messageErreur(erreur, 'Le rendez-vous n’a pas pu être pris.'));
    } finally {
      this.enCours.set(false);
    }
  }

  // Actions sur un rendez-vous

  protected ouvrirDeplacement(rdv: RendezVous): void {
    this.deplacement.reset({
      praticienId: rdv.praticienId,
      fauteuilId: rdv.fauteuilId,
      date: jourDe(rdv.debutLocal),
      heure: heure(rdv.debutLocal),
      dureeMinutes: rdv.dureeMinutes,
      motif: rdv.motif,
    });
    this.ouvrirAction({ id: rdv.id, type: 'deplacement' }, `#deplacement-heure-${rdv.id}`);
  }

  protected ouvrirAnnulation(rdv: RendezVous): void {
    this.cause.setValue('PATIENT');
    this.ouvrirAction({ id: rdv.id, type: 'annulation' }, `#annulation-${rdv.id} input`);
  }

  protected fermerAction(): void {
    this.actionOuverte.set(null);
    this.erreurAction.set(null);
  }

  protected actionSur(rdv: RendezVous, type: ActionOuverte['type']): boolean {
    const action = this.actionOuverte();
    return action?.id === rdv.id && action.type === type;
  }

  protected async deplacer(rdv: RendezVous): Promise<void> {
    if (this.deplacement.invalid) {
      this.deplacement.markAllAsTouched();
      return;
    }
    await this.executer(
      this.agenda.deplacer(rdv.id, saisieCreneau(this.deplacement), rdv.version),
      'Le rendez-vous n’a pas pu être déplacé.',
      'Rendez-vous déplacé.',
    );
  }

  protected async annuler(rdv: RendezVous): Promise<void> {
    await this.executer(
      this.agenda.annuler(rdv.id, this.cause.value, rdv.version),
      'Le rendez-vous n’a pas pu être annulé.',
      'Rendez-vous annulé. Le créneau est libéré.',
    );
  }

  protected async changerStatut(rdv: RendezVous, transition: Transition): Promise<void> {
    const messages: Record<Transition, string> = {
      arrivee: 'Arrivée du patient enregistrée.',
      absence: 'Absence enregistrée. Le créneau est libéré.',
      debut: 'Rendez-vous commencé.',
      fin: 'Rendez-vous terminé.',
    };
    await this.executer(
      this.agenda.transition(rdv.id, transition, rdv.version),
      'Le statut n’a pas pu être changé.',
      messages[transition],
    );
  }

  /** Exécute une action, affiche son résultat puis recharge la journée. */
  private async executer(
    action: Observable<RendezVous>,
    echec: string,
    succes: string,
  ): Promise<void> {
    this.enCours.set(true);
    this.erreurAction.set(null);
    this.message.set(null);
    try {
      await firstValueFrom(action);
      this.actionOuverte.set(null);
      this.message.set(succes);
      await this.chargerJournee(this.jourAffiche());
    } catch (erreur) {
      const texte = messageErreur(erreur, echec);
      if (this.actionOuverte()) {
        this.erreurAction.set(texte);
      } else {
        this.erreur.set(texte);
      }
    } finally {
      this.enCours.set(false);
    }
  }

  private ouvrirAction(action: ActionOuverte, premierChamp: string): void {
    this.erreurAction.set(null);
    this.actionOuverte.set(action);
    this.focaliser(premierChamp);
  }

  private conteneur(selecteur: string): HTMLElement | null {
    return this.element.nativeElement.querySelector<HTMLElement>(selecteur);
  }

  private focaliser(selecteur: string): void {
    afterNextRender(() => this.conteneur(selecteur)?.focus(), { injector: this.injector });
  }
}
