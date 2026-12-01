import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { destinationApresConnexion } from './gardes';
import { EtatSession, SessionService, codeErreur, messageErreur } from './session';

/** Codes d'erreur qui imposent de recommencer depuis le mot de passe. */
const CODES_RETOUR_AU_MOT_DE_PASSE = new Set([
  'IDENTITE_IDENTIFIANTS_INVALIDES',
  'IDENTITE_NON_AUTHENTIFIE',
]);

/**
 * Connexion en une ou deux étapes. Sur un compte à double authentification, le mot de passe mène
 * à la saisie du code de l'application d'authentification, ou d'un code de secours.
 */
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
  /** Vrai après un mot de passe correct, tant que le code n'est pas vérifié. */
  protected readonly codeAttendu = signal(this.session.etape() === 'MFA_A_VERIFIER');
  protected readonly codeDeSecours = signal(false);
  protected readonly formulaire = new FormGroup({
    identifiant: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    motDePasse: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });
  protected readonly formulaireCode = new FormGroup({
    code: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });
  private readonly code = this.formulaireCode.controls.code;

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
      const etat = await this.session.connecter(identifiant, motDePasse);
      this.formulaire.controls.motDePasse.reset();
      if (etat.etape === 'MFA_A_VERIFIER') {
        this.code.reset();
        this.codeAttendu.set(true);
      } else {
        await this.poursuivre(etat);
      }
    } catch (erreur) {
      this.formulaire.controls.motDePasse.reset();
      this.erreur.set(messageErreur(erreur, 'Connexion impossible pour le moment. Réessayez.'));
    } finally {
      this.envoiEnCours.set(false);
    }
  }

  protected async verifier(): Promise<void> {
    if (this.code.invalid) {
      this.code.markAsTouched();
      this.erreur.set('Saisissez le code de vérification.');
      return;
    }
    this.envoiEnCours.set(true);
    this.erreur.set(null);
    try {
      await this.poursuivre(await this.session.verifierCode(this.code.value.trim()));
    } catch (erreur) {
      this.code.reset();
      const code = codeErreur(erreur);
      if (code !== null && CODES_RETOUR_AU_MOT_DE_PASSE.has(code)) {
        this.session.oublier();
        this.codeAttendu.set(false);
      }
      this.erreur.set(messageErreur(erreur, 'Vérification impossible pour le moment. Réessayez.'));
    } finally {
      this.envoiEnCours.set(false);
    }
  }

  protected basculerCodeDeSecours(): void {
    this.codeDeSecours.update((valeur) => !valeur);
    this.code.reset();
    this.erreur.set(null);
  }

  /** Abandonne la session intermédiaire et revient au mot de passe. */
  protected async recommencer(): Promise<void> {
    await this.session.deconnecter();
    this.code.reset();
    this.erreur.set(null);
    this.codeDeSecours.set(false);
    this.codeAttendu.set(false);
  }

  private async poursuivre(etat: EtatSession): Promise<void> {
    await this.router.navigateByUrl(destinationApresConnexion(etat, this.parametres.get('retour')));
  }
}
