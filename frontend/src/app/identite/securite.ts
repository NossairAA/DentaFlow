import { Component, OnInit, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { EtatMfa, MfaService, PropositionMfa } from './mfa.service';
import { messageErreur } from './session';

const CODE_TOTP = /^\d{6}$/;

function controleCode(): FormControl<string> {
  return new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.pattern(CODE_TOTP)],
  });
}

/**
 * Double authentification du titulaire : activation par QR code, codes de secours montrés une
 * seule fois, régénération et désactivation avec un code valide.
 */
@Component({
  selector: 'app-securite',
  imports: [ReactiveFormsModule],
  templateUrl: './securite.html',
})
export class Securite implements OnInit {
  private readonly mfa = inject(MfaService);
  private readonly router = inject(Router);

  protected readonly etat = signal<EtatMfa | null>(null);
  protected readonly proposition = signal<PropositionMfa | null>(null);
  protected readonly codesSecours = signal<readonly string[] | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly message = signal<string | null>(null);
  protected readonly enCours = signal(false);
  /** Vrai si l'activation était imposée : la fin de l'enrôlement ouvre l'application. */
  private readonly imposee = signal(false);

  protected readonly formulaireActivation = new FormGroup({ code: controleCode() });
  protected readonly formulaireGestion = new FormGroup({ code: controleCode() });
  private readonly codeActivation = this.formulaireActivation.controls.code;
  private readonly codeGestion = this.formulaireGestion.controls.code;

  async ngOnInit(): Promise<void> {
    await this.charger();
  }

  protected async commencer(): Promise<void> {
    await this.executer(async () => {
      this.proposition.set(await this.mfa.proposer());
      this.codeActivation.reset();
    }, 'Le QR code n’a pas pu être préparé.');
  }

  protected async activer(): Promise<void> {
    if (this.codeActivation.invalid) {
      this.erreur.set('Saisissez le code à six chiffres affiché par votre application.');
      return;
    }
    await this.executer(async () => {
      this.imposee.set(this.etat()?.obligatoire ?? false);
      this.codesSecours.set(await this.mfa.activer(this.codeActivation.value));
      this.proposition.set(null);
      this.codeActivation.reset();
      await this.charger();
    }, 'La double authentification n’a pas pu être activée.');
  }

  protected async regenerer(): Promise<void> {
    if (!this.codeGestionValide()) {
      return;
    }
    await this.executer(async () => {
      this.codesSecours.set(await this.mfa.regenererCodesDeSecours(this.codeGestion.value));
      this.codeGestion.reset();
      await this.charger();
    }, 'Les codes de secours n’ont pas pu être régénérés.');
  }

  protected async desactiver(): Promise<void> {
    if (!this.codeGestionValide()) {
      return;
    }
    await this.executer(async () => {
      await this.mfa.desactiver(this.codeGestion.value);
      this.codeGestion.reset();
      this.message.set('La double authentification est désactivée.');
      await this.charger();
    }, 'La double authentification n’a pas pu être désactivée.');
  }

  /** L'utilisateur confirme avoir conservé ses codes : ils ne seront plus jamais affichés. */
  protected async terminer(): Promise<void> {
    this.codesSecours.set(null);
    if (this.imposee()) {
      await this.router.navigateByUrl('/');
    }
  }

  private codeGestionValide(): boolean {
    if (this.codeGestion.invalid) {
      this.erreur.set('Saisissez le code à six chiffres affiché par votre application.');
      return false;
    }
    return true;
  }

  private async charger(): Promise<void> {
    try {
      this.etat.set(await this.mfa.etat());
    } catch (erreur) {
      this.erreur.set(
        messageErreur(erreur, 'L’état de la double authentification est indisponible.'),
      );
    }
  }

  private async executer(action: () => Promise<void>, parDefaut: string): Promise<void> {
    this.enCours.set(true);
    this.erreur.set(null);
    this.message.set(null);
    try {
      await action();
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, parDefaut));
    } finally {
      this.enCours.set(false);
    }
  }
}
