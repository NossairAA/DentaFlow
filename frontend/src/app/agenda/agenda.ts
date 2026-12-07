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
  AgendaPeriode,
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
  jourSemaineCourt,
  libereLeCreneau,
  numeroDuJour,
  semaineLisible,
} from './agenda.service';
import {
  CreneauDisponible,
  Horaires,
  Intervalle,
  actifs,
  bornePassee,
  creneauxPourDeplacer,
  estPasse,
  etendue,
  fauteuilsLibres,
  fermeturesDans,
  heureDe,
  joursOuverts,
  minuteCourante,
  minutes,
  plagesDuJour,
  quartsLibres,
  semaineDe,
} from './disponibilites';
import { Apercu, ColonneGrille, CreneauGrille, GrilleAgenda } from './grille-agenda';
import { MiniCalendrier } from './mini-calendrier';
import { LienFactureRendezVous } from '../facturation/lien-facture-rendez-vous';
import { ActeOublie } from '../odontogramme/acte-oublie';

const JOUR_ISO = /^\d{4}-\d{2}-\d{2}$/;
const DELAI_RECHERCHE_MS = 300;
const LONGUEUR_MINIMALE_RECHERCHE = 2;
const DUREE_PAR_DEFAUT = 30;
/** Rafraîchissement de la ligne de l'heure courante et des créneaux passés. */
const RAFRAICHISSEMENT_MS = 60_000;

/** Vue de l'agenda : un jour, une colonne par praticien, ou une semaine pour un praticien. */
export type Vue = 'jour' | 'semaine';

/** Contenu du panneau latéral : un seul à la fois. */
type Panneau =
  | { readonly type: 'aucun' }
  | { readonly type: 'detail'; readonly id: string }
  | { readonly type: 'creation' }
  | { readonly type: 'deplacement' };

/** États présentés dans la légende, dans l'ordre du cycle de vie. */
const LEGENDE: readonly StatutRendezVous[] = ['PLANIFIE', 'ARRIVE', 'EN_COURS', 'TERMINE'];

/** Champs de saisie dans lesquels les raccourcis clavier ne s'appliquent pas. */
const CHAMPS_SAISIE = new Set(['INPUT', 'SELECT', 'TEXTAREA']);

/**
 * Agenda du cabinet, en vue jour (une colonne par praticien) ou semaine (un praticien, une colonne
 * par jour ouvert). Les rendez-vous sont placés à leur heure, les créneaux libres sont cliquables,
 * et un glissement choisit la durée. Un panneau latéral présente le rendez-vous choisi, la prise ou
 * le déplacement. Pendant un déplacement, la grille ne propose que les places où le rendez-vous tient
 * entièrement, sans conflit de praticien, de patient ni de fauteuil, y compris un autre jour de la
 * semaine. Le serveur reste seul juge.
 */
@Component({
  selector: 'app-agenda',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    GrilleAgenda,
    MiniCalendrier,
    LienFactureRendezVous,
    ActeOublie,
  ],
  templateUrl: './agenda.html',
  host: {
    '(document:keydown)': 'raccourci($event)',
    '(document:click)': 'clicExterieur($event)',
  },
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
  /** Vue lue dans l'adresse (`?vue=semaine`). Jour par défaut. */
  readonly vue = input<string>();
  /** Patient à présélectionner, lu dans l'adresse (`?patient=`), depuis sa fiche. */
  readonly patient = input<string>();

  protected readonly heure = heure;
  protected readonly heureDe = heureDe;
  protected readonly jourCourt = jourCourt;
  protected readonly jourDe = jourDe;
  protected readonly dureeLisible = dureeLisible;
  protected readonly enErreur = champEnErreur;
  protected readonly libellesStatuts = LIBELLES_STATUTS;
  protected readonly libellesMotifs = LIBELLES_MOTIFS;
  protected readonly libellesCauses = LIBELLES_CAUSES;
  protected readonly libellesSpecialites = LIBELLES_SPECIALITES;
  protected readonly motifs = Object.keys(LIBELLES_MOTIFS) as MotifRendezVous[];
  protected readonly causes = Object.keys(LIBELLES_CAUSES) as CauseAnnulation[];
  protected readonly legende = LEGENDE;
  protected readonly longueurMinimale = LONGUEUR_MINIMALE_RECHERCHE;

  protected readonly vueAffichee = computed<Vue>(() =>
    this.vue() === 'semaine' ? 'semaine' : 'jour',
  );
  protected readonly jourAffiche = computed(() => {
    const jour = this.jour();
    return jour && JOUR_ISO.test(jour) ? jour : jourDuCabinet();
  });
  private readonly horloge = signal(new Date());
  protected readonly aujourdhui = computed(() => jourDuCabinet(this.horloge()));

  protected readonly horaires = signal<Horaires | null>(null);
  protected readonly praticiens = signal<readonly Praticien[]>([]);
  protected readonly fauteuils = signal<readonly Fauteuil[]>([]);
  protected readonly periode = signal<AgendaPeriode | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly calendrierOuvert = signal(false);
  protected readonly afficherLiberes = signal(false);
  protected readonly filtre = new FormControl('', { nonNullable: true });
  private readonly praticienFiltre = toSignal(this.filtre.valueChanges, { initialValue: '' });

  private readonly role = computed(() => this.session.utilisateur()?.role);
  protected readonly peutCommencer = computed(
    () => this.role() === 'DENTISTE' || this.role() === 'ASSISTANT',
  );
  protected readonly peutTerminer = computed(() => this.role() === 'DENTISTE');
  /** Le dentiste et le secrétariat voient la facture d'un rendez-vous terminé. */
  protected readonly lectureFactures = computed(
    () => this.role() === 'DENTISTE' || this.role() === 'SECRETAIRE',
  );

  protected readonly praticiensActifs = computed(() => this.praticiens().filter((p) => p.actif));
  protected readonly fauteuilsActifs = computed(() => this.fauteuils().filter((f) => f.actif));
  protected readonly libellesFauteuils = computed(
    () => new Map(this.fauteuils().map((fauteuil) => [fauteuil.id, fauteuil.libelle])),
  );
  private readonly nomsPraticiens = computed(
    () => new Map(this.praticiens().map((praticien) => [praticien.id, praticien.nom])),
  );

  // Période affichée

  /** Jours affichés : le jour choisi, ou les jours ouverts de sa semaine. */
  protected readonly jours = computed<string[]>(() => {
    if (this.vueAffichee() === 'jour') {
      return [this.jourAffiche()];
    }
    const semaine = semaineDe(this.jourAffiche());
    const horaires = this.horaires();
    return horaires ? joursOuverts(horaires, semaine) : semaine;
  });
  /** Bornes de la lecture : la semaine entière en vue semaine, pour ne rien manquer. */
  private readonly bornesLecture = computed(() => {
    if (this.vueAffichee() === 'jour') {
      return { du: this.jourAffiche(), au: this.jourAffiche() };
    }
    const semaine = semaineDe(this.jourAffiche());
    return { du: semaine[0]!, au: semaine[6]! };
  });

  protected readonly titre = computed(() => {
    if (this.vueAffichee() === 'jour') {
      return jourLisible(this.jourAffiche());
    }
    const jours = this.jours();
    return semaineLisible(jours[0]!, jours[jours.length - 1]!);
  });
  protected readonly periodeContientAujourdhui = computed(() =>
    this.jours().includes(this.aujourdhui()),
  );

  /** Praticien de la vue semaine : celui du filtre, sinon le premier actif. */
  protected readonly praticienSemaine = computed(
    () => this.praticienFiltre() || this.praticiensActifs()[0]?.id || '',
  );

  // Grille

  protected readonly pas = computed(() => this.horaires()?.pasMinutes ?? 15);
  protected readonly dureeMaximale = computed(() => this.horaires()?.dureeMaximaleMinutes ?? 240);
  /** Étendue commune aux colonnes : de la première ouverture à la dernière fermeture. */
  protected readonly etendue = computed(() =>
    etendue(this.jours().flatMap((jour) => this.plagesDe(jour))),
  );
  private readonly maintenant = computed(() =>
    minuteCourante(this.aujourdhui(), this.aujourdhui(), this.horloge()),
  );
  private readonly tousLesRendezVous = computed(() => this.periode()?.rendezVous ?? []);
  private readonly parJour = computed(() => {
    const parJour = new Map<string, RendezVous[]>();
    for (const rdv of this.tousLesRendezVous()) {
      const jour = jourDe(rdv.debutLocal);
      parJour.set(jour, [...(parJour.get(jour) ?? []), rdv]);
    }
    return parJour;
  });

  /** Rendez-vous en cours de déplacement. Il peut appartenir à un autre jour que ceux affichés. */
  protected readonly deplace = signal<RendezVous | null>(null);

  protected readonly colonnes = computed<ColonneGrille[]>(() => {
    const bornes = this.etendue();
    if (!bornes) {
      return [];
    }
    if (this.vueAffichee() === 'semaine') {
      const praticien = this.praticiens().find((p) => p.id === this.praticienSemaine());
      return praticien ? this.jours().map((jour) => this.colonne(praticien, jour, bornes)) : [];
    }
    return this.praticiens()
      .filter((p) => !this.praticienFiltre() || p.id === this.praticienFiltre())
      .map((praticien) => this.colonne(praticien, this.jourAffiche(), bornes))
      .filter(
        (colonne) =>
          this.praticiens().find((p) => p.id === colonne.praticienId)?.actif ||
          colonne.rendezVous.length > 0,
      );
  });

  /** Rendez-vous annulés ou manqués de la période, présentés sous la grille. */
  protected readonly liberes = computed(() =>
    this.tousLesRendezVous().filter(
      (rdv) =>
        libereLeCreneau(rdv.statut) && this.dansLaVue(rdv.praticienId, jourDe(rdv.debutLocal)),
    ),
  );

  protected readonly nombreActifs = computed(() =>
    this.colonnes().reduce((total, colonne) => total + colonne.rendezVous.length, 0),
  );

  // Panneau

  protected readonly panneau = signal<Panneau>({ type: 'aucun' });
  protected readonly erreurPanneau = signal<string | null>(null);
  /** Rendez-vous présenté dans le panneau, relu dans la période après chaque rechargement. */
  protected readonly choisi = computed(() => {
    const panneau = this.panneau();
    return panneau.type === 'detail'
      ? (this.tousLesRendezVous().find((rdv) => rdv.id === panneau.id) ?? null)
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
    const date = this.valeurCreation().date;
    if (!date || !JOUR_ISO.test(date)) {
      return [];
    }
    return this.plagesDe(date).flatMap((plage) => {
      const liste: string[] = [];
      for (let minute = plage.debut; minute + this.pas() <= plage.fin; minute += this.pas()) {
        liste.push(heureDe(minute));
      }
      return liste;
    });
  });
  /** Durées proposées, complétées par la durée choisie en glissant si elle n'y figure pas. */
  protected readonly dureesCreation = computed(() => {
    const choisie = Number(this.valeurCreation().dureeMinutes);
    const durees: number[] = [...DUREES];
    return durees.includes(choisie) ? durees : [...durees, choisie].sort((a, b) => a - b);
  });

  // Déplacement
  protected readonly choixDeplacement = new FormGroup({
    jour: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    praticienId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    heure: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    fauteuilId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });
  private readonly valeurDeplacement = toSignal(this.choixDeplacement.valueChanges, {
    initialValue: this.choixDeplacement.getRawValue(),
  });
  /** Jours affichés proposés au déplacement, avec leur nombre de places. */
  protected readonly joursDeplacement = computed(() => {
    const praticienId = this.valeurDeplacement().praticienId;
    return this.jours().map((jour) => ({
      jour,
      places: praticienId ? this.placesPour(praticienId, jour).length : 0,
    }));
  });
  /** Débuts possibles pour le jour et le praticien choisis dans le formulaire de déplacement. */
  protected readonly heuresDeplacement = computed<readonly CreneauDisponible[]>(() => {
    const { jour, praticienId } = this.valeurDeplacement();
    return jour && praticienId ? this.placesPour(praticienId, jour) : [];
  });
  /** Fauteuils libres pour la place choisie, le rendez-vous déplacé ne se gênant pas lui-même. */
  protected readonly fauteuilsDeplacement = computed(() => {
    const deplace = this.deplace();
    const { jour, heure: heureChoisie } = this.valeurDeplacement();
    if (!deplace || !jour || !heureChoisie) {
      return [];
    }
    const debut = minutes(heureChoisie);
    const libres = fauteuilsLibres(
      this.rendezVousDu(jour),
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
      if (valeur.date && valeur.heure && valeur.praticienId) {
        return {
          praticienId: valeur.praticienId,
          jour: valeur.date,
          debut: minutes(valeur.heure),
          duree: Number(valeur.dureeMinutes),
          libelle: 'Nouveau rendez-vous',
        };
      }
    }
    const deplace = this.deplace();
    const choix = this.valeurDeplacement();
    if (
      panneau.type === 'deplacement' &&
      deplace &&
      choix.jour &&
      choix.heure &&
      choix.praticienId
    ) {
      return {
        praticienId: choix.praticienId,
        jour: choix.jour,
        debut: minutes(choix.heure),
        duree: deplace.dureeMinutes,
        libelle: 'Nouvelle place',
      };
    }
    return null;
  });

  constructor() {
    effect(() => {
      const { du, au } = this.bornesLecture();
      untracked(() => void this.chargerPeriode(du, au));
    });

    // La vue semaine montre un seul praticien : le filtre en désigne toujours un.
    effect(() => {
      const premier = this.praticiensActifs()[0]?.id;
      if (this.vueAffichee() === 'semaine' && !this.praticienFiltre() && premier) {
        untracked(() => this.filtre.setValue(premier));
      }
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

  private async chargerPeriode(du: string, au: string): Promise<void> {
    this.chargement.set(true);
    this.erreur.set(null);
    try {
      this.periode.set(await firstValueFrom(this.agenda.periode(du, au)));
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'L’agenda n’a pas pu être chargé.'));
    } finally {
      this.chargement.set(false);
    }
  }

  private recharger(): Promise<void> {
    const { du, au } = this.bornesLecture();
    return this.chargerPeriode(du, au);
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

  private plagesDe(jour: string): Intervalle[] {
    const horaires = this.horaires();
    return horaires ? plagesDuJour(horaires, jour) : [];
  }

  private rendezVousDu(jour: string): readonly RendezVous[] {
    return this.parJour().get(jour) ?? [];
  }

  private apresLe(jour: string): number | null {
    return bornePassee(jour, this.aujourdhui(), this.maintenant());
  }

  private colonne(praticien: Praticien, jour: string, bornes: Intervalle): ColonneGrille {
    const tous = this.rendezVousDu(jour);
    const siens = actifs(tous).filter((rdv) => rdv.praticienId === praticien.id);
    const plages = this.plagesDe(jour);
    const semaine = this.vueAffichee() === 'semaine';
    const aujourdhui = jour === this.aujourdhui();
    const compte = `${siens.length} rendez-vous`;
    return {
      cle: `${praticien.id}|${jour}`,
      praticienId: praticien.id,
      jour,
      titre: semaine ? jourSemaineCourt(jour) : praticien.nom,
      sousTitre: semaine
        ? `${jourLisible(jour)}, ${compte}`
        : `${LIBELLES_SPECIALITES[praticien.specialite]}, ${compte}`,
      numero: semaine ? numeroDuJour(jour) : null,
      aujourdhui,
      rendezVous: siens,
      passes: new Set(
        siens
          .filter((rdv) => estPasse(rdv, this.aujourdhui(), this.maintenant()))
          .map((rdv) => rdv.id),
      ),
      libres: praticien.actif
        ? quartsLibres(plages, tous, praticien.id, this.pas(), this.apresLe(jour))
        : [],
      disponibles: this.deplace() ? this.placesPour(praticien.id, jour) : null,
      fermetures: fermeturesDans(plages, bornes),
      maintenant: aujourdhui ? this.maintenant() : null,
    };
  }

  /** Places possibles pour le rendez-vous déplacé, chez un praticien, un jour donné. */
  private placesPour(praticienId: string, jour: string): CreneauDisponible[] {
    const deplace = this.deplace();
    const praticien = this.praticiens().find((p) => p.id === praticienId);
    if (!deplace || !praticien?.actif) {
      return [];
    }
    return creneauxPourDeplacer({
      plages: this.plagesDe(jour),
      rendezVous: this.rendezVousDu(jour),
      deplace,
      praticienId,
      fauteuils: this.fauteuilsActifs().map((f) => f.id),
      pas: this.pas(),
      apres: this.apresLe(jour),
    });
  }

  private dansLaVue(praticienId: string, jour: string): boolean {
    if (!this.jours().includes(jour)) {
      return false;
    }
    if (this.vueAffichee() === 'semaine') {
      return praticienId === this.praticienSemaine();
    }
    return !this.praticienFiltre() || praticienId === this.praticienFiltre();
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

  private naviguer(parametres: { jour?: string; vue?: Vue }): void {
    void this.router.navigate([], {
      queryParams: { ...parametres, patient: null },
      queryParamsHandling: 'merge',
    });
    if (this.panneau().type === 'detail') {
      this.fermerPanneau();
    }
    if (this.deplace()) {
      this.choixDeplacement.patchValue({ heure: '', fauteuilId: '' });
    }
  }

  protected aller(jour: string): void {
    this.calendrierOuvert.set(false);
    this.naviguer({ jour });
  }

  /** Période précédente ou suivante : un jour en vue jour, une semaine en vue semaine. */
  protected allerA(sens: -1 | 1): void {
    this.aller(decalerJour(this.jourAffiche(), this.vueAffichee() === 'jour' ? sens : 7 * sens));
  }

  protected changerVue(vue: Vue): void {
    if (vue !== this.vueAffichee()) {
      this.naviguer({ vue, jour: this.jourAffiche() });
    }
  }

  protected basculerCalendrier(): void {
    this.calendrierOuvert.update((ouvert) => !ouvert);
  }

  /** Raccourcis clavier façon agenda en ligne, hors des champs de saisie et de la grille. */
  protected raccourci(evenement: KeyboardEvent): void {
    if (evenement.key === 'Escape') {
      if (this.calendrierOuvert()) {
        this.calendrierOuvert.set(false);
      } else if (this.panneau().type !== 'aucun') {
        this.fermerPanneau();
      }
      return;
    }
    const cible = evenement.target as HTMLElement | null;
    if (
      evenement.ctrlKey ||
      evenement.metaKey ||
      evenement.altKey ||
      (cible && (CHAMPS_SAISIE.has(cible.tagName) || cible.closest('.grille-agenda')))
    ) {
      return;
    }
    const actions: Record<string, () => void> = {
      t: () => this.aller(this.aujourdhui()),
      j: () => this.changerVue('jour'),
      s: () => this.changerVue('semaine'),
      ArrowLeft: () => this.allerA(-1),
      ArrowRight: () => this.allerA(1),
    };
    const touche = evenement.key.length === 1 ? evenement.key.toLowerCase() : evenement.key;
    const action = actions[touche];
    if (action) {
      evenement.preventDefault();
      action();
    }
  }

  protected clicExterieur(evenement: MouseEvent): void {
    const cible = evenement.target as HTMLElement | null;
    if (this.calendrierOuvert() && !cible?.closest('.selecteur-date')) {
      this.calendrierOuvert.set(false);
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
      creneau?.praticienId ||
      (this.vueAffichee() === 'semaine' ? this.praticienSemaine() : this.praticienFiltre()) ||
      (this.praticiensActifs()[0]?.id ?? '');
    const jour = creneau?.jour ?? this.jourAffiche();
    const debut = creneau?.debut ?? null;
    const duree = creneau?.duree ?? DUREE_PAR_DEFAUT;
    const libres =
      debut === null
        ? this.fauteuilsActifs().map((f) => f.id)
        : fauteuilsLibres(
            this.rendezVousDu(jour),
            this.fauteuilsActifs().map((f) => f.id),
            { debut, fin: debut + duree },
            null,
          );
    this.creation.reset({
      praticienId,
      fauteuilId: libres[0] ?? this.fauteuilsActifs()[0]?.id ?? '',
      date: jour,
      heure: debut === null ? '' : heureDe(debut),
      dureeMinutes: duree,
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
      const jour = jourDe(rdv.debutLocal);
      this.patientChoisi.set(null);
      this.message.set(
        `Rendez-vous pris pour ${patient.prenom} ${patient.nom} le ${jourCourt(jour)} à ${heure(rdv.debutLocal)}.`,
      );
      if (this.jours().includes(jour)) {
        await this.recharger();
      } else {
        this.aller(jour);
      }
      this.panneau.set({ type: 'detail', id: rdv.id });
    } catch (erreur) {
      this.erreurPanneau.set(messageErreur(erreur, 'Le rendez-vous n’a pas pu être pris.'));
    } finally {
      this.enCours.set(false);
    }
  }

  // Déplacement

  protected commencerDeplacement(rdv: RendezVous): void {
    this.deplace.set(rdv);
    const origine = jourDe(rdv.debutLocal);
    const jour = this.jours().includes(origine) ? origine : this.jours()[0]!;
    this.choixDeplacement.reset({ jour, praticienId: rdv.praticienId, heure: '', fauteuilId: '' });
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
    const disponible = this.placesPour(creneau.praticienId, creneau.jour).find(
      (c) => c.debut === creneau.debut,
    );
    this.choixDeplacement.setValue({
      jour: creneau.jour,
      praticienId: creneau.praticienId,
      heure: heureDe(creneau.debut),
      fauteuilId: disponible?.fauteuilId ?? '',
    });
    this.focaliser('#confirmer-deplacement');
  }

  protected reinitialiserHeureDeplacement(): void {
    this.choixDeplacement.patchValue({ heure: '', fauteuilId: '' });
  }

  protected async confirmerDeplacement(): Promise<void> {
    const deplace = this.deplace();
    if (!deplace || this.choixDeplacement.invalid) {
      this.choixDeplacement.markAllAsTouched();
      this.erreurPanneau.set('Choisissez la nouvelle place dans la grille ou dans la liste.');
      return;
    }
    const choix = this.choixDeplacement.getRawValue();
    const reussi = await this.executer(
      this.agenda.deplacer(
        deplace.id,
        {
          praticienId: choix.praticienId,
          fauteuilId: choix.fauteuilId,
          debut: `${choix.jour}T${choix.heure}`,
          dureeMinutes: deplace.dureeMinutes,
          motif: deplace.motif,
        },
        deplace.version,
      ),
      'Le rendez-vous n’a pas pu être déplacé.',
      `Rendez-vous déplacé au ${jourCourt(choix.jour)} à ${choix.heure}.`,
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
    if (deplace && this.jours().includes(jourDe(deplace.debutLocal))) {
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

  /** Exécute une action, affiche son résultat puis recharge la période. Vrai si elle a réussi. */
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
      await this.recharger();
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
