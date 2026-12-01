import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { EtatSession, Role, SessionService } from './session';

/** Retour après connexion : seulement un chemin interne, jamais une autre origine. */
export function retourSur(valeur: string | null): string {
  return valeur && valeur.startsWith('/') && !valeur.startsWith('//') ? valeur : '/';
}

/** Première page après une connexion complète : l'étape en cours passe avant le retour demandé. */
export function destinationApresConnexion(etat: EtatSession, retour: string | null): string {
  switch (etat.etape) {
    case 'MOT_DE_PASSE_A_CHANGER':
      return '/mot-de-passe';
    case 'MFA_A_CONFIGURER':
      return '/securite';
    default:
      return retourSur(retour);
  }
}

/**
 * Exige une session. Un mot de passe provisoire mène d'abord au changement de mot de passe, puis
 * une double authentification imposée par le rôle mène à son activation.
 */
export const exigeSession: CanActivateFn = (_route, etat) => {
  const session = inject(SessionService);
  const utilisateur = session.utilisateur();
  const router = inject(Router);
  if (!utilisateur) {
    return router.createUrlTree(['/connexion'], { queryParams: { retour: etat.url } });
  }
  if (utilisateur.motDePasseProvisoire && !etat.url.startsWith('/mot-de-passe')) {
    return router.createUrlTree(['/mot-de-passe']);
  }
  if (
    session.mfaAConfigurer() &&
    !etat.url.startsWith('/securite') &&
    !etat.url.startsWith('/mot-de-passe')
  ) {
    return router.createUrlTree(['/securite']);
  }
  return true;
};

/** Exige l'un des rôles. Le serveur refuse de toute façon : la garde évite seulement un écran vide. */
export function exigeRole(...roles: Role[]): CanActivateFn {
  return () => {
    const role = inject(SessionService).utilisateur()?.role;
    return role && roles.includes(role) ? true : inject(Router).createUrlTree(['/']);
  };
}

/** La page de connexion n'a pas de sens pour un utilisateur déjà connecté. */
export const exigeAnonyme: CanActivateFn = () =>
  inject(SessionService).connecte() ? inject(Router).createUrlTree(['/']) : true;
