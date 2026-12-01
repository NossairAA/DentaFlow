import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { retourSur } from './gardes';
import { SessionService, messageErreur } from './session';

@Component({
  selector: 'app-connexion',
  imports: [ReactiveFormsModule],
  templateUrl: './connexion.html',
})
export class Connexion {
  private readonly session = inject(SessionService);
  private readonly router = inject(Router);
  private readonly parametres = inject(ActivatedRoute).snapshot.queryParamMap;

  protected readonly sessionExpiree = this.parametres.has('expiree');
  protected readonly erreur = signal<string | null>(null);
  protected readonly envoiEnCours = signal(false);
  protected readonly formulaire = new FormGroup({
    identifiant: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    motDePasse: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });

  protected async envoyer(): Promise<void> {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      this.erreur.set('Saisissez votre identifiant et votre mot de passe.');
      return;
    }
    this.envoiEnCours.set(true);
    this.erreur.set(null);
    const { identifiant, motDePasse } = this.formulaire.getRawValue();
    try {
      const utilisateur = await this.session.connecter(identifiant, motDePasse);
      await this.router.navigateByUrl(
        utilisateur.motDePasseProvisoire
          ? '/mot-de-passe'
          : retourSur(this.parametres.get('retour')),
      );
    } catch (erreur) {
      this.formulaire.controls.motDePasse.reset();
      this.erreur.set(messageErreur(erreur, 'Connexion impossible pour le moment. Réessayez.'));
    } finally {
      this.envoiEnCours.set(false);
    }
  }
}
