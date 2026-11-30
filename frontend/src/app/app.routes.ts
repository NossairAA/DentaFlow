import { Routes } from '@angular/router';

/** Les écrans métier sont ajoutés par tranche. Une route inconnue revient à l'accueil. */
export const routes: Routes = [{ path: '**', redirectTo: '' }];
