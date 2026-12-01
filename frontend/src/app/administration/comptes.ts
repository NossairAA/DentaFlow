import { Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable, firstValueFrom } from 'rxjs';
import { LIBELLES_ROLES, Role, SessionService, messageErreur } from '../identite/session';
import { Compte, ComptesService, PageComptes } from './comptes.service';

const TAILLE_PAGE = 20;
const LONGUEUR_MINIMALE = 12;

@Component({
  selector: 'app-comptes',
  imports: [ReactiveFormsModule],
  templateUrl: './comptes.html',
})
export class Comptes {
  private readonly comptes = inject(ComptesService);
  private readonly session = inject(SessionService);

  protected readonly roles = Object.keys(LIBELLES_ROLES) as Role[];
  protected readonly libelles = LIBELLES_ROLES;
  protected readonly longueurMinimale = LONGUEUR_MINIMALE;
  protected readonly moi = computed(() => this.session.utilisateur()?.id);

  protected readonly page = signal<PageComptes | null>(null);
  protected readonly numeroPage = signal(0);
  protected readonly pages = computed(() => {
    const page = this.page();
    return page ? Math.max(1, Math.ceil(page.total / page.taille)) : 1;
  });
  protected readonly message = signal<string | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);
  protected readonly compteAReinitialiser = signal<Compte | null>(null);

  protected readonly creation = new FormGroup({
    identifiant: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern(/^[A-Za-z0-9][A-Za-z0-9._-]{2,49}$/)],
    }),
    nomAffiche: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100)],
    }),
    role: new FormControl<Role>('ASSISTANT', { nonNullable: true }),
    motDePasseProvisoire: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(LONGUEUR_MINIMALE)],
    }),
  });

  protected readonly reinitialisation = new FormGroup({
    motDePasseProvisoire: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.minLength(LONGUEUR_MINIMALE)],
    }),
  });

  constructor() {
    void this.charger(0);
  }

  protected async charger(numero: number): Promise<void> {
    try {
      this.page.set(await firstValueFrom(this.comptes.lister(numero, TAILLE_PAGE)));
      this.numeroPage.set(numero);
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'La liste des comptes n’a pas pu être chargée.'));
    }
  }

  protected async creer(): Promise<void> {
    if (this.creation.invalid) {
      this.creation.markAllAsTouched();
      this.signalerErreur(
        `Vérifiez le formulaire : identifiant de 3 à 50 caractères (lettres, chiffres, point, tiret), nom obligatoire, mot de passe provisoire d’au moins ${LONGUEUR_MINIMALE} caractères.`,
      );
      return;
    }
    const valeur = this.creation.getRawValue();
    const cree = await this.executer(this.comptes.creer(valeur), 'Le compte n’a pas pu être créé.');
    if (cree) {
      this.creation.reset({ role: 'ASSISTANT' });
      this.message.set(
        `Compte ${cree.identifiant} créé. Transmettez le mot de passe provisoire à son titulaire par un canal sûr : il devra le changer à sa première connexion.`,
      );
    }
  }

  protected changerRole(compte: Compte, role: string): void {
    void this.executer(
      this.comptes.changerRole(compte.id, role as Role),
      'Le rôle n’a pas pu être changé.',
      `Rôle de ${compte.identifiant} changé. Ses sessions ouvertes sont fermées.`,
    );
  }

  protected basculerActivation(compte: Compte): void {
    void this.executer(
      compte.actif ? this.comptes.desactiver(compte.id) : this.comptes.reactiver(compte.id),
      'Le compte n’a pas pu être modifié.',
      compte.actif
        ? `Compte ${compte.identifiant} désactivé. Ses sessions ouvertes sont fermées.`
        : `Compte ${compte.identifiant} réactivé.`,
    );
  }

  protected deverrouiller(compte: Compte): void {
    void this.executer(
      this.comptes.deverrouiller(compte.id),
      'Le compte n’a pas pu être déverrouillé.',
      `Compte ${compte.identifiant} déverrouillé.`,
    );
  }

  protected reinitialiserDoubleAuthentification(compte: Compte): void {
    void this.executer(
      this.comptes.reinitialiserDoubleAuthentification(compte.id),
      'La double authentification n’a pas pu être réinitialisée.',
      `Double authentification de ${compte.identifiant} réinitialisée. Ses sessions ouvertes sont fermées.`,
    );
  }

  /** Le dentiste et l'administrateur doivent activer la double authentification. */
  protected mfaImposee(compte: Compte): boolean {
    return compte.role === 'DENTISTE' || compte.role === 'ADMIN';
  }

  protected preparerReinitialisation(compte: Compte): void {
    this.reinitialisation.reset();
    this.compteAReinitialiser.set(compte);
  }

  protected async reinitialiser(): Promise<void> {
    const compte = this.compteAReinitialiser();
    if (!compte) {
      return;
    }
    if (this.reinitialisation.invalid) {
      this.reinitialisation.markAllAsTouched();
      this.signalerErreur(
        `Le mot de passe provisoire contient au moins ${LONGUEUR_MINIMALE} caractères.`,
      );
      return;
    }
    const resultat = await this.executer(
      this.comptes.reinitialiserMotDePasse(
        compte.id,
        this.reinitialisation.getRawValue().motDePasseProvisoire,
      ),
      'Le mot de passe n’a pas pu être réinitialisé.',
      `Mot de passe de ${compte.identifiant} réinitialisé. Ses sessions ouvertes sont fermées.`,
    );
    if (resultat) {
      this.compteAReinitialiser.set(null);
    }
  }

  protected annulerReinitialisation(): void {
    this.compteAReinitialiser.set(null);
  }

  private signalerErreur(message: string): void {
    this.message.set(null);
    this.erreur.set(message);
  }

  /** Exécute une action, affiche son résultat et recharge la page courante. */
  private async executer(
    action: Observable<Compte>,
    echec: string,
    succes?: string,
  ): Promise<Compte | null> {
    this.enCours.set(true);
    this.erreur.set(null);
    this.message.set(null);
    try {
      const compte = await firstValueFrom(action);
      if (succes) {
        this.message.set(succes);
      }
      await this.charger(this.numeroPage());
      return compte;
    } catch (erreur) {
      this.signalerErreur(messageErreur(erreur, echec));
      return null;
    } finally {
      this.enCours.set(false);
    }
  }
}
