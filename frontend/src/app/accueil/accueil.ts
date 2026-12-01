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

  /** Modules prévus par la roadmap, affichés comme tels tant qu'ils ne sont pas livrés. */
  protected readonly modulesAVenir = [
    { titre: 'Patients', description: 'Dossiers administratifs et antécédents fictifs.' },
    { titre: 'Agenda', description: 'Rendez-vous du cabinet par praticien.' },
    { titre: 'Soins et facturation', description: 'Actes réalisés, factures et avoirs.' },
  ] as const;

  protected readonly utilisateur = this.session.utilisateur;
  protected readonly libelleRole = computed(() => {
    const utilisateur = this.utilisateur();
    return utilisateur ? LIBELLES_ROLES[utilisateur.role] : '';
  });
}
