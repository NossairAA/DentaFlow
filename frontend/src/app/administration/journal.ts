import { Component, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { LIBELLES_ROLES, Role, messageErreur } from '../identite/session';
import {
  Anomalie,
  EntreeAudit,
  JournalService,
  PageJournal,
  VerificationChaine,
} from './journal.service';

const TAILLE_PAGE = 50;

const LIBELLES_ACTIONS: Readonly<Record<string, string>> = {
  CONNEXION_REUSSIE: 'Connexion',
  CONNEXION_ECHOUEE: 'Échec de connexion',
  DECONNEXION: 'Déconnexion',
  SESSION_FERMEE: 'Session fermée par le serveur',
  COMPTE_VERROUILLE: 'Compte verrouillé',
  MOT_DE_PASSE_CHANGE: 'Changement de mot de passe',
  COMPTE_CREE: 'Création de compte',
  ROLE_CHANGE: 'Changement de rôle',
  COMPTE_DESACTIVE: 'Désactivation de compte',
  COMPTE_REACTIVE: 'Réactivation de compte',
  COMPTE_DEVERROUILLE: 'Déverrouillage de compte',
  MOT_DE_PASSE_REINITIALISE: 'Réinitialisation de mot de passe',
};

const LIBELLES_MOTIFS: Readonly<Record<string, string>> = {
  COMPTE_INCONNU: 'compte inconnu',
  COMPTE_VERROUILLE: 'compte verrouillé',
  COMPTE_DESACTIVE: 'compte désactivé',
  MOT_DE_PASSE_INCORRECT: 'mot de passe incorrect',
  MOT_DE_PASSE_ACTUEL_INCORRECT: 'mot de passe actuel incorrect',
  DUREE_MAXIMALE: 'durée maximale atteinte',
  COMPTE_MODIFIE: 'compte modifié',
};

const LIBELLES_RESSOURCES: Readonly<Record<string, string>> = {
  COMPTE: 'Compte',
};

const LIBELLES_ANOMALIES: Readonly<Record<Anomalie, string>> = {
  NUMERO_INATTENDU: 'une entrée manque ou a été insérée',
  CHAINAGE_ROMPU: 'le lien avec l’entrée précédente est rompu',
  CONTENU_ALTERE: 'son contenu a été modifié',
};

const FORMAT_DATE = new Intl.DateTimeFormat('fr-FR', {
  dateStyle: 'short',
  timeStyle: 'medium',
  timeZone: 'Europe/Paris',
});

/** Date et heure de Paris, quel que soit le fuseau du navigateur. */
export function dateHeure(instant: string): string {
  return FORMAT_DATE.format(new Date(instant));
}

/** Libellé d'une action, ou son code si elle est inconnue du front. */
export function libelleAction(entree: Pick<EntreeAudit, 'action'>): string {
  return LIBELLES_ACTIONS[entree.action] ?? entree.action;
}

export function libelleMotif(motif: string): string {
  return LIBELLES_MOTIFS[motif] ?? motif;
}

/** Bilan lisible d'une vérification de la chaîne. */
export function bilanVerification(verification: VerificationChaine): string {
  const date = dateHeure(verification.verifieeLe);
  if (verification.integre) {
    return `Journal intègre : ${verification.entreesVerifiees} entrées vérifiées le ${date}.`;
  }
  const cause = verification.anomalie ? LIBELLES_ANOMALIES[verification.anomalie] : 'anomalie';
  return `Journal altéré à l’entrée n° ${verification.numeroEnDefaut} : ${cause}. ${verification.entreesVerifiees} entrées précédentes sont intègres. Vérification du ${date}.`;
}

@Component({
  selector: 'app-journal',
  templateUrl: './journal.html',
})
export class Journal {
  private readonly journal = inject(JournalService);

  protected readonly page = signal<PageJournal | null>(null);
  protected readonly numeroPage = signal(0);
  protected readonly pages = computed(() => {
    const page = this.page();
    return page ? Math.max(1, Math.ceil(page.total / page.taille)) : 1;
  });
  protected readonly erreur = signal<string | null>(null);
  protected readonly verification = signal<VerificationChaine | null>(null);
  protected readonly verificationEnCours = signal(false);

  protected readonly dateHeure = dateHeure;
  protected readonly libelleAction = libelleAction;
  protected readonly libelleMotif = libelleMotif;
  protected readonly bilan = computed(() => {
    const verification = this.verification();
    return verification ? bilanVerification(verification) : null;
  });

  constructor() {
    void this.charger(0);
  }

  protected libelleRole(role: string | null): string {
    return role && role in LIBELLES_ROLES ? LIBELLES_ROLES[role as Role] : (role ?? '');
  }

  protected libelleRessource(type: string | null): string {
    return type ? (LIBELLES_RESSOURCES[type] ?? type) : '';
  }

  protected async charger(numero: number): Promise<void> {
    this.erreur.set(null);
    try {
      this.page.set(await firstValueFrom(this.journal.lister(numero, TAILLE_PAGE)));
      this.numeroPage.set(numero);
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'Le journal n’a pas pu être chargé.'));
    }
  }

  protected async verifier(): Promise<void> {
    this.verificationEnCours.set(true);
    this.erreur.set(null);
    this.verification.set(null);
    try {
      this.verification.set(await firstValueFrom(this.journal.verifier()));
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur, 'La vérification n’a pas pu être effectuée.'));
    } finally {
      this.verificationEnCours.set(false);
    }
  }
}
