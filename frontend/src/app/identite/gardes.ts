import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Role, SessionService } from './session';

/** Retour après connexion : seulement un chemin interne, jamais une autre origine. */
export function retourSur(valeur: string | null): string {
  return valeur && valeur.startsWith('/') && !valeur.startsWith('//') ? valeur : '/';
}

/** Exige une session. Un mot de passe provisoire mène d'abord au changement de mot de passe. */
export const exigeSession: CanActivateFn = (_route, etat) => {
  const utilisateur = inject(SessionService).utilisateur();
  const router = inject(Router);
  if (!utilisateur) {
    return router.createUrlTree(['/connexion'], { queryParams: { retour: etat.url } });
  }
  if (utilisateur.motDePasseProvisoire && !etat.url.startsWith('/mot-de-passe')) {
    return router.createUrlTree(['/mot-de-passe']);
  }
  return true;
};

/** Exige un rôle. Le serveur refuse de toute façon : la garde évite seulement un écran vide. */
export function exigeRole(role: Role): CanActivateFn {
  return () =>
    inject(SessionService).utilisateur()?.role === role
      ? true
      : inject(Router).createUrlTree(['/']);
}

/** La page de connexion n'a pas de sens pour un utilisateur déjà connecté. */
export const exigeAnonyme: CanActivateFn = () =>
  inject(SessionService).connecte() ? inject(Router).createUrlTree(['/']) : true;
