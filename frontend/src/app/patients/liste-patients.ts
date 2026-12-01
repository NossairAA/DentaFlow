import { Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { messageErreur } from '../identite/session';
import { PagePatients, PatientsService, dateLisible, facultatif } from './patients.service';

const TAILLE_PAGE = 20;
const LONGUEUR_MINIMALE_RECHERCHE = 2;

@Component({
  selector: 'app-liste-patients',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './liste-patients.html',
})
export class ListePatients {
  private readonly patients = inject(PatientsService);
  private readonly router = inject(Router);

  protected readonly dateLisible = dateLisible;
  protected readonly page = signal<PagePatients | null>(null);
  protected readonly numeroPage = signal(0);
  protected readonly pages = computed(() => {
    const page = this.page();
    return page ? Math.max(1, Math.ceil(page.total / page.taille)) : 1;
  });
  protected readonly erreur = signal<string | null>(null);
  protected readonly erreurCreation = signal<string | null>(null);
  protected readonly enCours = signal(false);

  protected readonly recherche = new FormGroup({
    texte: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(100)] }),
    inclureArchives: new FormControl(false, { nonNullable: true }),
  });

  protected readonly creation = new FormGroup({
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

  constructor() {
    void this.charger(0);
  }

  protected rechercher(): void {
    const texte = this.recherche.getRawValue().texte.trim();
    if (texte.length > 0 && texte.length < LONGUEUR_MINIMALE_RECHERCHE) {
      this.erreur.set(`Saisissez au moins ${LONGUEUR_MINIMALE_RECHERCHE} lettres pour rechercher.`);
      return;
    }
    void this.charger(0);
  }

  protected async charger(numero: number): Promise<void> {
    const { texte, inclureArchives } = this.recherche.getRawValue();
    this.erreur.set(null);
    try {
      this.page.set(
        await firstValueFrom(this.patients.rechercher(texte, inclureArchives, numero, TAILLE_PAGE)),
      );
      this.numeroPage.set(numero);
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'La liste des patients n’a pas pu être chargée.'));
    }
  }

  protected async creer(): Promise<void> {
    if (this.creation.invalid) {
      this.creation.markAllAsTouched();
      this.erreurCreation.set(
        'Vérifiez le formulaire : nom, prénom et date de naissance obligatoires, téléphone en chiffres, courriel valide.',
      );
      return;
    }
    const valeur = this.creation.getRawValue();
    this.enCours.set(true);
    this.erreurCreation.set(null);
    try {
      const patient = await firstValueFrom(
        this.patients.creer({
          nom: valeur.nom,
          prenom: valeur.prenom,
          dateNaissance: valeur.dateNaissance,
          telephone: facultatif(valeur.telephone),
          courriel: facultatif(valeur.courriel),
          adresse: facultatif(valeur.adresse),
        }),
      );
      await this.router.navigate(['/patients', patient.id]);
    } catch (erreur) {
      this.erreurCreation.set(messageErreur(erreur, 'Le dossier n’a pas pu être créé.'));
    } finally {
      this.enCours.set(false);
    }
  }
}
