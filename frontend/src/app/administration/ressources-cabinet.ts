import { Component, ElementRef, OnInit, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable, firstValueFrom } from 'rxjs';
import {
  AgendaService,
  CompteDisponible,
  Fauteuil,
  LIBELLES_SPECIALITES,
  Praticien,
  Specialite,
} from '../agenda/agenda.service';
import { champEnErreur, focaliserPremierChampInvalide } from '../commun/formulaires';
import { messageErreur } from '../identite/session';

/**
 * Praticiens et fauteuils du cabinet, gérés par l'administrateur. Un praticien est rattaché à un
 * compte dentiste actif. Rien ne se supprime : une ressource se désactive, une fois ses rendez-vous à
 * venir déplacés ou annulés.
 */
@Component({
  selector: 'app-ressources-cabinet',
  imports: [ReactiveFormsModule],
  templateUrl: './ressources-cabinet.html',
})
export class RessourcesCabinet implements OnInit {
  private readonly agenda = inject(AgendaService);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly enErreur = champEnErreur;
  protected readonly libellesSpecialites = LIBELLES_SPECIALITES;
  protected readonly specialites = Object.keys(LIBELLES_SPECIALITES) as Specialite[];

  protected readonly praticiens = signal<readonly Praticien[]>([]);
  protected readonly fauteuils = signal<readonly Fauteuil[]>([]);
  protected readonly comptes = signal<readonly CompteDisponible[]>([]);
  protected readonly message = signal<string | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  /** Fauteuil dont le libellé est en cours de modification. */
  protected readonly fauteuilEnEdition = signal<string | null>(null);
  protected readonly aucunCompte = computed(() => this.comptes().length === 0);

  protected readonly nouveauPraticien = new FormGroup({
    utilisateurId: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    specialite: new FormControl<Specialite>('OMNIPRATIQUE', { nonNullable: true }),
  });

  protected readonly nouveauFauteuil = new FormGroup({
    libelle: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(40)],
    }),
  });

  protected readonly renommage = new FormGroup({
    libelle: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(40)],
    }),
  });

  ngOnInit(): void {
    void this.charger();
  }

  private async charger(): Promise<void> {
    try {
      const [praticiens, fauteuils, comptes] = await Promise.all([
        firstValueFrom(this.agenda.praticiens()),
        firstValueFrom(this.agenda.fauteuils()),
        firstValueFrom(this.agenda.comptesDisponibles()),
      ]);
      this.praticiens.set(praticiens);
      this.fauteuils.set(fauteuils);
      this.comptes.set(comptes);
      const choisi = this.nouveauPraticien.controls.utilisateurId;
      if (!comptes.some((compte) => compte.id === choisi.value)) {
        choisi.setValue(comptes[0]?.id ?? '');
      }
    } catch (erreur) {
      this.erreur.set(
        messageErreur(erreur, 'Les ressources du cabinet n’ont pas pu être chargées.'),
      );
    }
  }

  protected async creerPraticien(): Promise<void> {
    if (this.nouveauPraticien.invalid) {
      this.nouveauPraticien.markAllAsTouched();
      return;
    }
    const { utilisateurId, specialite } = this.nouveauPraticien.getRawValue();
    if (
      await this.executer(
        this.agenda.creerPraticien(utilisateurId, specialite),
        'Le praticien n’a pas pu être ajouté.',
        'Praticien ajouté.',
      )
    ) {
      this.nouveauPraticien.controls.specialite.setValue('OMNIPRATIQUE');
    }
  }

  protected async changerSpecialite(praticien: Praticien, evenement: Event): Promise<void> {
    const specialite = (evenement.target as HTMLSelectElement).value as Specialite;
    await this.executer(
      this.agenda.modifierPraticien(praticien, specialite, praticien.actif),
      'La spécialité n’a pas pu être modifiée.',
      `Spécialité de ${praticien.nom} enregistrée.`,
    );
  }

  protected async basculerPraticien(praticien: Praticien): Promise<void> {
    await this.executer(
      this.agenda.modifierPraticien(praticien, praticien.specialite, !praticien.actif),
      'Le praticien n’a pas pu être modifié.',
      praticien.actif ? `${praticien.nom} est désactivé.` : `${praticien.nom} est réactivé.`,
    );
  }

  protected async creerFauteuil(): Promise<void> {
    if (this.nouveauFauteuil.invalid) {
      this.nouveauFauteuil.markAllAsTouched();
      focaliserPremierChampInvalide(
        this.element.nativeElement.querySelector<HTMLElement>('#formulaire-fauteuil'),
      );
      return;
    }
    if (
      await this.executer(
        this.agenda.creerFauteuil(this.nouveauFauteuil.controls.libelle.value),
        'Le fauteuil n’a pas pu être ajouté.',
        'Fauteuil ajouté.',
      )
    ) {
      this.nouveauFauteuil.reset();
    }
  }

  protected editerFauteuil(fauteuil: Fauteuil): void {
    this.renommage.reset({ libelle: fauteuil.libelle });
    this.fauteuilEnEdition.set(fauteuil.id);
  }

  protected async renommerFauteuil(fauteuil: Fauteuil): Promise<void> {
    if (this.renommage.invalid) {
      this.renommage.markAllAsTouched();
      return;
    }
    if (
      await this.executer(
        this.agenda.modifierFauteuil(
          fauteuil,
          this.renommage.controls.libelle.value,
          fauteuil.actif,
        ),
        'Le fauteuil n’a pas pu être renommé.',
        'Fauteuil renommé.',
      )
    ) {
      this.fauteuilEnEdition.set(null);
    }
  }

  protected async basculerFauteuil(fauteuil: Fauteuil): Promise<void> {
    await this.executer(
      this.agenda.modifierFauteuil(fauteuil, fauteuil.libelle, !fauteuil.actif),
      'Le fauteuil n’a pas pu être modifié.',
      fauteuil.actif ? `${fauteuil.libelle} est désactivé.` : `${fauteuil.libelle} est réactivé.`,
    );
  }

  /** Exécute une écriture, affiche son résultat et recharge les listes. Vrai si elle a réussi. */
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
