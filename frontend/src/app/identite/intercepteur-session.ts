import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { SessionService } from './session';

/**
 * Une réponse 401 hors des appels de session signifie que le serveur a fermé la session :
 * inactivité, durée maximale, compte modifié. L'utilisateur est renvoyé vers la connexion.
 */
export const intercepteurSession: HttpInterceptorFn = (requete, suivant) => {
  const session = inject(SessionService);
  const router = inject(Router);
  return suivant(requete).pipe(
    catchError((erreur: unknown) => {
      if (
        erreur instanceof HttpErrorResponse &&
        erreur.status === 401 &&
        !requete.url.startsWith('/api/v1/session')
      ) {
        session.oublier();
        void router.navigate(['/connexion'], { queryParams: { expiree: 1 } });
      }
      return throwError(() => erreur);
    }),
  );
};
