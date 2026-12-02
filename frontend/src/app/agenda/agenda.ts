import {
  Component,
  DestroyRef,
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
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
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
  StatutRendezVous,
  Transition,
  decalerJour,
  dureeLisible,
  heure,
  jourCourt,
  jourDe,
  jourDuCabinet,
  jourLisible,
  libereLeCreneau,
} from './agenda.service';
import {
  CreneauDisponible,
  Horaires,
  Intervalle,
  actifs,
  bornePassee,
  creneauxPourDeplacer,
  etendue,
  fauteuilsLibres,
  heureDe,
  minuteCourante,
  minutes,
  plagesDuJour,
  quartsLibres,
} from './disponibilites';
import { Apercu, ColonneGrille, CreneauGrille, GrilleAgenda } from './grille-agenda';

const JOUR_ISO = /^\d{4}-\d{2}-\d{2}$/;
const DELAI_RECHERCHE_MS = 300;
const LONGUEUR_MINIMALE_RECHERCHE = 2;
const DUREE_PAR_DEFAUT = 30;
/** Rafraîchissement de la ligne de l'heure courante et des créneaux passés. */
const RAFRAICHISSEMENT_MS = 60_000;

/** Contenu du panneau latéral : un seul à la fois. */
type Panneau =
  | { readonly type: 'aucun' }
  | { readonly type: 'detail'; readonly id: string }
  | { readonly type: 'creation' }
  | { readonly type: 'deplacement' };

/** États présentés dans la légende, dans l'ordre du cycle de vie. */
const LEGENDE: readonly StatutRendezVous[] = ['PLANIFIE', 'ARRIVE', 'EN_COURS', 'TERMINE'];

/**
 * Agenda d'un jour : une grille horaire par praticien, avec les rendez-vous placés à leur heure et
 * les créneaux libres cliquables. Un panneau latéral présente le rendez-vous choisi, la prise ou le
 * déplacement. Pendant un déplacement, la grille ne propose que les débuts où le rendez-vous tient
 * entièrement, sans conflit de praticien, de patient ni de fauteuil. Le serveur reste seul juge.
 */
@Component({
  selector: 'app-agenda',
  imports: [ReactiveFormsModule, RouterLink, GrilleAgenda],
  templateUrl: './agenda.html',
  host: { '(document:keydown.escape)': 'echap()' },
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
  protected readonly heureDe = heureDe;
  protected readonly jourCourt = jourCourt;
  protected readonly jourDe = jourDe;
  protected readonly dureeLisible = dureeLisible;
  protected readonly jourLisible = jourLisible;
  protected readonly enErreur = champEnErreur;
  protected readonly libellesStatuts = LIBELLES_STATUTS;
  protected readonly libellesMotifs = LIBELLES_MOTIFS;
  protected readonly libellesCauses = LIBELLES_CAUSES;
  protected readonly libellesSpecialites = LIBELLES_SPECIALITES;
  protected readonly motifs = Object.keys(LIBELLES_MOTIFS) as MotifRendezVous[];
  protected readonly causes = Object.keys(LIBELLES_CAUSES) as CauseAnnulation[];
  protected readonly durees = DUREES;
  protected readonly legende = LEGENDE;
  protected readonly longueurMinimale = LONGUEUR_MINIMALE_RECHERCHE;

  protected readonly jourAffiche = computed(() => {
    const jour = this.jour();
    return jour && JOUR_ISO.test(jour) ? jour : jourDuCabinet();
  });
  private readonly horloge = signal(new Date());
  protected readonly aujourdhui = computed(() => jourDuCabinet(this.horloge()));

  protected readonly horaires = signal<Horaires | null>(null);
  protected readonly praticiens = signal<readonly Praticien[]>([]);
  protected readonly fauteuils = signal<readonly Fauteuil[]>([]);
  protected readonly journee = signal<AgendaJour | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly filtre = new FormControl('', { nonNullable: true });
  private readonly praticienFiltre = toSignal(this.filtre.valueChanges, { initialValue: '' });
  protected readonly afficherLiberes = signal(false);

  private readonly role = computed(() => this.session.utilisateur()?.role);
  protected readonly peutCommencer = computed(
    () => this.role() === 'DENTISTE' || this.role() === 'ASSISTANT',
  );
  protected readonly peutTerminer = computed(() => this.role() === 'DENTISTE');

  protected readonly praticiensActifs = computed(() => this.praticiens().filter((p) => p.actif));
  protected readonly fauteuilsActifs = computed(() => this.fauteuils().filter((f) => f.actif));
  protected readonly libellesFauteuils = computed(
    () => new Map(this.fauteuils().map((fauteuil) => [fauteuil.id, fauteuil.libelle])),
  );
  private readonly nomsPraticiens = computed(
    () => new Map(this.praticiens().map((praticien) => [praticien.id, praticien.nom])),
  );

  // Grille

  protected readonly pas = computed(() => this.horaires()?.pasMinutes ?? 15);
  protected readonly plages = computed(() => {
    const horaires = this.horaires();
    return horaires ? plagesDuJour(horaires, this.jourAffiche()) : [];
  });
  protected readonly etendue = computed(() => etendue(this.plages()));
  /** Pauses entre deux plages d'ouverture, grisées dans la grille. */
  protected readonly fermetures = computed<Intervalle[]>(() => {
    const plages = this.plages();
    return plages
      .slice(1)
      .map((plage, indice) => ({ debut: plages[indice]!.fin, fin: plage.debut }))
      .filter((pause) => pause.fin > pause.debut);
  });
  protected readonly maintenant = computed(() =>
    minuteCourante(this.jourAffiche(), this.aujourdhui(), this.horloge()),
  );
  private readonly apres = computed(() =>
    bornePassee(this.jourAffiche(), this.aujourdhui(), this.maintenant()),
  );
  private readonly rendezVousDuJour = computed(() => this.journee()?.rendezVous ?? []);

  /** Rendez-vous en cours de déplacement. Il peut appartenir à un autre jour que celui affiché. */
  protected readonly deplace = signal<RendezVous | null>(null);

  protected readonly colonnes = computed<ColonneGrille[]>(() => {
    const filtre = this.praticienFiltre();
    const tous = this.rendezVousDuJour();
    const actifsDuJour = actifs(tous);
    const deplace = this.deplace();
    return this.praticiens()
      .filter((praticien) => !filtre || praticien.id === filtre)
      .map((praticien) => {
        const siens = actifsDuJour.filter((rdv) => rdv.praticienId === praticien.id);
        return {
          praticien,
          rendezVous: siens,
          libres: praticien.actif
            ? quartsLibres(this.plages(), tous, praticien.id, this.pas(), this.apres())
            : [],
          disponibles: deplace ? this.disponiblesPour(praticien, deplace) : null,
        };
      })
      .filter((colonne) => colonne.praticien.actif || colonne.rendezVous.length > 0);
  });

  /** Rendez-vous annulés ou manqués du jour, présentés sous la grille. */
  protected readonly liberes = computed(() => {
    const filtre = this.praticienFiltre();
    return this.rendezVousDuJour().filter(
      (rdv) => libereLeCreneau(rdv.statut) && (!filtre || rdv.praticienId === filtre),
    );
  });

  protected readonly nombreActifs = computed(() =>
    this.colonnes().reduce((total, colonne) => total + colonne.rendezVous.length, 0),
  );

  // Panneau

  protected readonly panneau = signal<Panneau>({ type: 'aucun' });
  protected readonly erreurPanneau = signal<string | null>(null);
  /** Rendez-vous présenté dans le panneau, relu dans la journée après chaque rechargement. */
  protected readonly choisi = computed(() => {
    const panneau = this.panneau();
    return panneau.type === 'detail'
      ? (this.rendezVousDuJour().find((rdv) => rdv.id === panneau.id) ?? null)
      : null;
  });
  protected readonly confirmationAnnulation = signal(false);
  protected readonly cause = new FormControl<CauseAnnulation>('PATIENT', { nonNullable: true });

  // Prise de rendez-vous
  protected readonly patientChoisi = signal<PatientCourt | null>(null);
  protected readonly resultats = signal<readonly LignePatient[] | null>(null);
  protected readonly rechercheTropCourte = signal(false);
  protected readonly recherchePatient = new FormControl('', { nonNullable: true });
  protected readonly creation = new FormGroup({
    praticienId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    fauteuilId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    date: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    heure: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    dureeMinutes: new FormControl(DUREE_PAR_DEFAUT, { nonNullable: true }),
    motif: new FormControl<MotifRendezVous>('CONSULTATION', { nonNullable: true }),
  });
  private readonly valeurCreation = toSignal(this.creation.valueChanges, {
    initialValue: this.creation.getRawValue(),
  });
  /** Heures proposées à la prise : chaque quart d'heure des plages d'ouverture du jour choisi. */
  protected readonly heuresCreation = computed(() => {
    const horaires = this.horaires();
    const date = this.valeurCreation().date;
    if (!horaires || !date || !JOUR_ISO.test(date)) {
      return [];
    }
    return plagesDuJour(horaires, date).flatMap((plage) => {
      const liste: string[] = [];
      for (let minute = plage.debut; minute + this.pas() <= plage.fin; minute += this.pas()) {
        liste.push(heureDe(minute));
      }
      return liste;
    });
  });

  // Déplacement
  protected readonly choixDeplacement = new FormGroup({
    praticienId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    heure: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    fauteuilId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });
  private readonly valeurDeplacement = toSignal(this.choixDeplacement.valueChanges, {
    initialValue: this.choixDeplacement.getRawValue(),
  });
  /** Débuts possibles chez le praticien choisi dans le formulaire de déplacement. */
  protected readonly heuresDeplacement = computed<readonly CreneauDisponible[]>(() => {
    const praticienId = this.valeurDeplacement().praticienId;
    return this.colonnes().find((c) => c.praticien.id === praticienId)?.disponibles ?? [];
  });
  /** Fauteuils libres pour le créneau choisi, le rendez-vous déplacé ne se gênant pas lui-même. */
  protected readonly fauteuilsDeplacement = computed(() => {
    const deplace = this.deplace();
    const heureChoisie = this.valeurDeplacement().heure;
    if (!deplace || !heureChoisie) {
      return [];
    }
    const debut = minutes(heureChoisie);
    const libres = fauteuilsLibres(
      this.rendezVousDuJour(),
      this.fauteuilsActifs().map((f) => f.id),
      { debut, fin: debut + deplace.dureeMinutes },
      deplace.id,
    );
    return this.fauteuilsActifs().filter((f) => libres.includes(f.id));
  });

  /** Bloc fantôme : nouveau rendez-vous en préparation, ou place choisie pour un déplacement. */
  protected readonly apercu = computed<Apercu | null>(() => {
    const panneau = this.panneau();
    if (panneau.type === 'creation') {
      const valeur = this.valeurCreation();
      if (valeur.date === this.jourAffiche() && valeur.heure && valeur.praticienId) {
        return {
          praticienId: valeur.praticienId,
          debut: minutes(valeur.heure),
          duree: Number(valeur.dureeMinutes),
          libelle: 'Nouveau rendez-vous',
        };
      }
    }
    const deplace = this.deplace();
    const choix = this.valeurDeplacement();
    if (panneau.type === 'deplacement' && deplace && choix.heure && choix.praticienId) {
      return {
        praticienId: choix.praticienId,
        debut: minutes(choix.heure),
        duree: deplace.dureeMinutes,
        libelle: 'Nouvelle place',
      };
    }
    return null;
  });

  constructor() {
    effect(() => {
      const jour = this.jourAffiche();
      untracked(() => void this.chargerJournee(jour));
    });

    const minuterie = setInterval(() => this.horloge.set(new Date()), RAFRAICHISSEMENT_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(minuterie));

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
              this.erreurPanneau.set(messageErreur(erreur, 'La recherche n’a pas abouti.'));
              return EMPTY;
            }),
          );
        }),
        takeUntilDestroyed(),
      )
      .subscribe((page) => this.resultats.set(page.elements));

    // Une place choisie dans le formulaire de déplacement propose son premier fauteuil libre.
    this.choixDeplacement.controls.heure.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe((valeur) => {
        const creneau = this.heuresDeplacement().find((c) => heureDe(c.debut) === valeur);
        if (creneau) {
          this.choixDeplacement.controls.fauteuilId.setValue(creneau.fauteuilId);
        }
      });
  }

  ngOnInit(): void {
    void this.demarrer();
  }

  /** Le formulaire présélectionné attend les ressources, pour proposer un praticien et un fauteuil. */
  private async demarrer(): Promise<void> {
    await this.chargerRessources();
    const patient = this.patient();
    if (patient) {
      await this.preselectionnerPatient(patient);
    }
  }

  private async chargerRessources(): Promise<void> {
    try {
      const [horaires, praticiens, fauteuils] = await Promise.all([
        firstValueFrom(this.agenda.horaires()),
        firstValueFrom(this.agenda.praticiens()),
        firstValueFrom(this.agenda.fauteuils()),
      ]);
      this.horaires.set(horaires);
      this.praticiens.set(praticiens);
      this.fauteuils.set(fauteuils);
    } catch (erreur) {
      this.erreur.set(
        messageErreur(erreur, 'Les ressources du cabinet n’ont pas pu être chargées.'),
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

  private disponiblesPour(praticien: Praticien, deplace: RendezVous): CreneauDisponible[] {
    if (!praticien.actif) {
      return [];
    }
    return creneauxPourDeplacer({
      plages: this.plages(),
      rendezVous: this.rendezVousDuJour(),
      deplace,
      praticienId: praticien.id,
      fauteuils: this.fauteuilsActifs().map((f) => f.id),
      pas: this.pas(),
      apres: this.apres(),
    });
  }

  protected nomPraticien(id: string): string {
    return this.nomsPraticiens().get(id) ?? 'Praticien inconnu';
  }

  protected libelleFauteuil(id: string): string {
    return this.libellesFauteuils().get(id) ?? 'Fauteuil inconnu';
  }

  protected classeStatut(statut: StatutRendezVous): string {
    return `pastille-statut pastille-${statut.toLowerCase()}`;
  }

  // Navigation

  protected aller(jour: string): void {
    void this.router.navigate([], {
      queryParams: { jour, patient: null },
      queryParamsHandling: 'merge',
    });
    if (this.panneau().type === 'detail') {
      this.fermerPanneau();
    }
    if (this.deplace()) {
      this.choixDeplacement.patchValue({ heure: '', fauteuilId: '' });
    }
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

  protected fermerPanneau(): void {
    if (this.panneau().type === 'deplacement') {
      this.deplace.set(null);
    }
    this.panneau.set({ type: 'aucun' });
    this.erreurPanneau.set(null);
    this.confirmationAnnulation.set(false);
  }

  protected echap(): void {
    if (this.panneau().type !== 'aucun') {
      this.fermerPanneau();
    }
  }

  // Détail

  protected choisirRendezVous(rdv: RendezVous): void {
    if (this.deplace()) {
      return;
    }
    this.erreurPanneau.set(null);
    this.confirmationAnnulation.set(false);
    this.panneau.set({ type: 'detail', id: rdv.id });
    this.focaliser('#titre-panneau');
  }

  // Prise de rendez-vous

  protected ouvrirCreation(creneau?: CreneauGrille): void {
    const praticienId =
      creneau?.praticienId || this.praticienFiltre() || (this.praticiensActifs()[0]?.id ?? '');
    const debut = creneau?.debut ?? null;
    const libres =
      debut === null
        ? this.fauteuilsActifs().map((f) => f.id)
        : fauteuilsLibres(
            this.rendezVousDuJour(),
            this.fauteuilsActifs().map((f) => f.id),
            { debut, fin: debut + DUREE_PAR_DEFAUT },
            null,
          );
    this.creation.reset({
      praticienId,
      fauteuilId: libres[0] ?? this.fauteuilsActifs()[0]?.id ?? '',
      date: this.jourAffiche(),
      heure: debut === null ? '' : heureDe(debut),
      dureeMinutes: DUREE_PAR_DEFAUT,
      motif: 'CONSULTATION',
    });
    this.erreurPanneau.set(null);
    this.panneau.set({ type: 'creation' });
    this.focaliser(this.patientChoisi() ? '#creation-motif' : '#creation-patient');
  }

  protected fermerCreation(): void {
    this.patientChoisi.set(null);
    this.resultats.set(null);
    this.recherchePatient.setValue('', { emitEvent: false });
    this.fermerPanneau();
  }

  protected choisirPatient(patient: LignePatient): void {
    this.patientChoisi.set({ id: patient.id, nom: patient.nom, prenom: patient.prenom });
    this.resultats.set(null);
    this.recherchePatient.setValue('', { emitEvent: false });
    this.focaliser('#creation-motif');
  }

  protected changerPatient(): void {
    this.patientChoisi.set(null);
    this.focaliser('#creation-patient');
  }

  protected async planifier(): Promise<void> {
    const patient = this.patientChoisi();
    if (!patient || this.creation.invalid) {
      this.creation.markAllAsTouched();
      this.erreurPanneau.set(
        patient
          ? 'Corrigez les champs signalés pour prendre le rendez-vous.'
          : 'Choisissez d’abord le patient.',
      );
      if (patient) {
        focaliserPremierChampInvalide(this.conteneur('#formulaire-rendez-vous'));
      } else {
        this.focaliser('#creation-patient');
      }
      return;
    }
    const valeur = this.creation.getRawValue();
    const saisie: SaisieCreneau = {
      praticienId: valeur.praticienId,
      fauteuilId: valeur.fauteuilId,
      debut: `${valeur.date}T${valeur.heure}`,
      dureeMinutes: Number(valeur.dureeMinutes),
      motif: valeur.motif,
    };
    this.enCours.set(true);
    this.erreurPanneau.set(null);
    try {
      const rdv = await firstValueFrom(this.agenda.planifier(patient.id, saisie));
      this.patientChoisi.set(null);
      this.message.set(
        `Rendez-vous pris pour ${patient.prenom} ${patient.nom} le ${jourCourt(jourDe(rdv.debutLocal))} à ${heure(rdv.debutLocal)}.`,
      );
      this.panneau.set({ type: 'detail', id: rdv.id });
      if (jourDe(rdv.debutLocal) === this.jourAffiche()) {
        await this.chargerJournee(this.jourAffiche());
      } else {
        this.aller(jourDe(rdv.debutLocal));
        this.panneau.set({ type: 'detail', id: rdv.id });
      }
    } catch (erreur) {
      this.erreurPanneau.set(messageErreur(erreur, 'Le rendez-vous n’a pas pu être pris.'));
    } finally {
      this.enCours.set(false);
    }
  }

  // Déplacement

  protected commencerDeplacement(rdv: RendezVous): void {
    this.deplace.set(rdv);
    this.choixDeplacement.reset({ praticienId: rdv.praticienId, heure: '', fauteuilId: '' });
    this.erreurPanneau.set(null);
    this.message.set(null);
    this.panneau.set({ type: 'deplacement' });
    this.focaliser('#titre-panneau');
  }

  /** Place choisie dans la grille, au clic ou par dépôt. */
  protected placer(creneau: CreneauGrille): void {
    if (!this.deplace()) {
      return;
    }
    if (this.panneau().type !== 'deplacement') {
      this.panneau.set({ type: 'deplacement' });
    }
    const disponible = this.colonnes()
      .find((colonne) => colonne.praticien.id === creneau.praticienId)
      ?.disponibles?.find((c) => c.debut === creneau.debut);
    this.choixDeplacement.setValue({
      praticienId: creneau.praticienId,
      heure: heureDe(creneau.debut),
      fauteuilId: disponible?.fauteuilId ?? '',
    });
    this.focaliser('#confirmer-deplacement');
  }

  protected changerPraticienDeplacement(): void {
    this.choixDeplacement.patchValue({ heure: '', fauteuilId: '' });
  }

  protected async confirmerDeplacement(): Promise<void> {
    const deplace = this.deplace();
    if (!deplace || this.choixDeplacement.invalid) {
      this.choixDeplacement.markAllAsTouched();
      this.erreurPanneau.set('Choisissez le nouveau créneau dans la grille ou dans la liste.');
      return;
    }
    const choix = this.choixDeplacement.getRawValue();
    const nouveau = `${jourCourt(this.jourAffiche())} à ${choix.heure}`;
    const reussi = await this.executer(
      this.agenda.deplacer(
        deplace.id,
        {
          praticienId: choix.praticienId,
          fauteuilId: choix.fauteuilId,
          debut: `${this.jourAffiche()}T${choix.heure}`,
          dureeMinutes: deplace.dureeMinutes,
          motif: deplace.motif,
        },
        deplace.version,
      ),
      'Le rendez-vous n’a pas pu être déplacé.',
      `Rendez-vous déplacé au ${nouveau}.`,
    );
    if (reussi) {
      this.deplace.set(null);
      this.panneau.set({ type: 'detail', id: deplace.id });
    }
  }

  protected abandonnerDeplacement(): void {
    const deplace = this.deplace();
    this.deplace.set(null);
    this.erreurPanneau.set(null);
    if (deplace && jourDe(deplace.debutLocal) === this.jourAffiche()) {
      this.panneau.set({ type: 'detail', id: deplace.id });
    } else {
      this.panneau.set({ type: 'aucun' });
    }
  }

  protected revenirAuJourDOrigine(): void {
    const deplace = this.deplace();
    if (deplace) {
      this.aller(jourDe(deplace.debutLocal));
    }
  }

  // Actions sur le rendez-vous choisi

  protected async annuler(rdv: RendezVous): Promise<void> {
    if (
      await this.executer(
        this.agenda.annuler(rdv.id, this.cause.value, rdv.version),
        'Le rendez-vous n’a pas pu être annulé.',
        'Rendez-vous annulé. Le créneau est libéré.',
      )
    ) {
      this.confirmationAnnulation.set(false);
    }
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

  /** Exécute une action, affiche son résultat puis recharge la journée. Vrai si elle a réussi. */
  private async executer(
    action: Observable<RendezVous>,
    echec: string,
    succes: string,
  ): Promise<boolean> {
    this.enCours.set(true);
    this.erreurPanneau.set(null);
    this.message.set(null);
    try {
      await firstValueFrom(action);
      this.message.set(succes);
      await this.chargerJournee(this.jourAffiche());
      return true;
    } catch (erreur) {
      this.erreurPanneau.set(messageErreur(erreur, echec));
      return false;
    } finally {
      this.enCours.set(false);
    }
  }

  private conteneur(selecteur: string): HTMLElement | null {
    return this.element.nativeElement.querySelector<HTMLElement>(selecteur);
  }

  private focaliser(selecteur: string): void {
    afterNextRender(() => this.conteneur(selecteur)?.focus(), { injector: this.injector });
  }
}
