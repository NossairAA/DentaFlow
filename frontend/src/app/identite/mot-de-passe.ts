import { Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { SessionService, messageErreur } from './session';

export const LONGUEUR_MINIMALE = 12;

@Component({
  selector: 'app-mot-de-passe',
  imports: [ReactiveFormsModule],
  templateUrl: './mot-de-passe.html',
})
export class MotDePasse {
  private readonly session = inject(SessionService);
  private readonly router = inject(Router);

  protected readonly longueurMinimale = LONGUEUR_MINIMALE;
  protected readonly provisoire = computed(
    () => this.session.utilisateur()?.motDePasseProvisoire ?? false,
  );
  protected readonly erreur = signal<string | null>(null);
  protected readonly succes = signal(false);
  protected readonly envoiEnCours = signal(false);
  protected readonly formulaire = new FormGroup({
    actuel: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    nouveau: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(LONGUEUR_MINIMALE)],
    }),
    confirmation: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });

  protected async envoyer(): Promise<void> {
    this.succes.set(false);
    const { actuel, nouveau, confirmation } = this.formulaire.getRawValue();
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      this.erreur.set(
        `Remplissez les trois champs. Le nouveau mot de passe contient au moins ${LONGUEUR_MINIMALE} caractères.`,
      );
      return;
    }
    if (nouveau !== confirmation) {
      this.erreur.set('La confirmation ne correspond pas au nouveau mot de passe.');
      return;
    }
    this.envoiEnCours.set(true);
    this.erreur.set(null);
    const etaitProvisoire = this.provisoire();
    try {
      await this.session.changerMotDePasse(actuel, nouveau);
      this.formulaire.reset();
      if (etaitProvisoire) {
        await this.router.navigateByUrl('/');
      } else {
        this.succes.set(true);
      }
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'Le mot de passe n’a pas pu être changé. Réessayez.'));
    } finally {
      this.envoiEnCours.set(false);
    }
  }
}
