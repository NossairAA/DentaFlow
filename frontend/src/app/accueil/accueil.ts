import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LIBELLES_ROLES, SessionService } from '../identite/session';

@Component({
  selector: 'app-accueil',
  imports: [RouterLink],
  templateUrl: './accueil.html',
})
export class Accueil {
  private readonly session = inject(SessionService);

  protected readonly utilisateur = this.session.utilisateur;
  protected readonly libelleRole = computed(() => {
    const utilisateur = this.utilisateur();
    return utilisateur ? LIBELLES_ROLES[utilisateur.role] : '';
  });
}
