import { Routes } from '@angular/router';
import { Comptes } from './administration/comptes';
import { Journal } from './administration/journal';
import { RessourcesCabinet } from './administration/ressources-cabinet';
import { Accueil } from './accueil/accueil';
import { Catalogue } from './catalogue/catalogue';
import { Connexion } from './identite/connexion';
import { exigeAnonyme, exigeRole, exigeSession } from './identite/gardes';
import { MotDePasse } from './identite/mot-de-passe';
import { ListePatients } from './patients/liste-patients';
import { Securite } from './identite/securite';

/**
 * Toute page exige une session, sauf la connexion. Les gardes ne font qu'éviter un écran vide :
 * chaque appel d'API est contrôlé par le serveur. Une route inconnue revient à l'accueil.
 */
export const routes: Routes = [
  {
    path: 'connexion',
    component: Connexion,
    canActivate: [exigeAnonyme],
    title: 'Connexion | DentaFlow',
  },
  {
    path: 'mot-de-passe',
    component: MotDePasse,
    canActivate: [exigeSession],
    title: 'Mot de passe | DentaFlow',
  },
  {
    path: 'securite',
    component: Securite,
    canActivate: [exigeSession],
    title: 'Double authentification | DentaFlow',
  },
  {
    path: 'patients',
    component: ListePatients,
    canActivate: [exigeSession, exigeRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE')],
    title: 'Patients | DentaFlow',
  },
  {
    path: 'patients/:id',
    // Chargée à la demande, avec ses sections de rendez-vous et de factures.
    loadComponent: () =>
      import('./patients/fiche-patient').then((module) => module.FichePatientPage),
    canActivate: [exigeSession, exigeRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE')],
    title: 'Dossier patient | DentaFlow',
  },
  {
    path: 'patients/:id/schema-dentaire',
    // Chargée à la demande : réservée au dentiste et à l'assistant.
    loadComponent: () =>
      import('./odontogramme/schema-dentaire').then((module) => module.SchemaDentairePage),
    canActivate: [exigeSession, exigeRole('DENTISTE', 'ASSISTANT')],
    title: 'Schéma dentaire | DentaFlow',
  },
  {
    path: 'agenda',
    // Page la plus lourde : chargée à la demande, hors du bundle initial.
    loadComponent: () => import('./agenda/agenda').then((module) => module.Agenda),
    canActivate: [exigeSession, exigeRole('DENTISTE', 'ASSISTANT', 'SECRETAIRE')],
    title: 'Agenda | DentaFlow',
  },
  {
    path: 'facturation',
    // Chargée à la demande : réservée au dentiste et au secrétariat.
    loadComponent: () => import('./facturation/factures').then((module) => module.Factures),
    canActivate: [exigeSession, exigeRole('DENTISTE', 'SECRETAIRE')],
    title: 'Facturation | DentaFlow',
  },
  {
    path: 'facturation/:id',
    loadComponent: () => import('./facturation/facture').then((module) => module.FacturePage),
    canActivate: [exigeSession, exigeRole('DENTISTE', 'SECRETAIRE')],
    title: 'Facture | DentaFlow',
  },
  {
    path: 'catalogue',
    component: Catalogue,
    canActivate: [exigeSession],
    title: 'Catalogue des actes | DentaFlow',
  },
  {
    path: 'administration/agenda',
    component: RessourcesCabinet,
    canActivate: [exigeSession, exigeRole('ADMIN')],
    title: 'Praticiens et fauteuils | DentaFlow',
  },
  {
    path: 'administration/comptes',
    component: Comptes,
    canActivate: [exigeSession, exigeRole('ADMIN')],
    title: 'Comptes | DentaFlow',
  },
  {
    path: 'administration/journal',
    component: Journal,
    canActivate: [exigeSession, exigeRole('ADMIN')],
    title: 'Journal d’audit | DentaFlow',
  },
  {
    path: '',
    pathMatch: 'full',
    component: Accueil,
    canActivate: [exigeSession],
    title: 'DentaFlow',
  },
  { path: '**', redirectTo: '' },
];
