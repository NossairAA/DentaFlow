import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { routes } from './app.routes';
import { intercepteurSession } from './identite/intercepteur-session';
import { SessionService } from './identite/session';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    // La protection XSRF d'HttpClient est active par défaut : cookie XSRF-TOKEN, en-tête X-XSRF-TOKEN.
    provideHttpClient(withFetch(), withInterceptors([intercepteurSession])),
    // L'état de la session est connu avant la première navigation, pour que les gardes décident.
    provideAppInitializer(() => inject(SessionService).charger()),
  ],
};
