import { Component, input } from '@angular/core';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { champEnErreur, dateDuJour } from '../commun/formulaires';
import { SaisiePatient, facultatif } from './patients.service';

const DATE_MINIMALE = '1900-01-01';

/** Refuse une date de naissance future ou antérieure à 1900. Le serveur contrôle aussi. */
function dateNaissancePlausible(controle: AbstractControl<string>): ValidationErrors | null {
  const valeur = controle.value;
  if (!valeur) {
    return null;
  }
  if (valeur > dateDuJour()) {
    return { future: true };
  }
  return valeur < DATE_MINIMALE ? { tropAncienne: true } : null;
}

/** Formulaire d'identité et de coordonnées, partagé par la création et la fiche. */
export function formulaireIdentite() {
  return new FormGroup({
    nom: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100)],
    }),
    prenom: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100)],
    }),
    dateNaissance: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, dateNaissancePlausible],
    }),
    telephone: new FormControl('', {
      nonNullable: true,
      validators: [Validators.maxLength(20), Validators.pattern(/^[0-9 +().-]*$/)],
    }),
    courriel: new FormControl('', {
      nonNullable: true,
      validators: [Validators.email, Validators.maxLength(254)],
    }),
    adresse: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(300)] }),
  });
}

export type FormulaireIdentite = ReturnType<typeof formulaireIdentite>;

/** Saisie envoyée au serveur : espaces superflus retirés, champs facultatifs vides à null. */
export function saisieIdentite(formulaire: FormulaireIdentite): SaisiePatient {
  const valeur = formulaire.getRawValue();
  return {
    nom: valeur.nom.trim(),
    prenom: valeur.prenom.trim(),
    dateNaissance: valeur.dateNaissance,
    telephone: facultatif(valeur.telephone),
    courriel: facultatif(valeur.courriel),
    adresse: facultatif(valeur.adresse),
  };
}

/**
 * Champs d'identité et de coordonnées, groupés en deux ensembles, avec un message d'erreur sous
 * chaque champ. Les identifiants des champs sont préfixés pour rester uniques dans la page.
 */
@Component({
  selector: 'app-champs-identite',
  imports: [ReactiveFormsModule],
  templateUrl: './champs-identite.html',
  host: { class: 'champs-identite' },
})
export class ChampsIdentite {
  readonly formulaire = input.required<FormulaireIdentite>();
  readonly prefixe = input.required<string>();

  protected readonly enErreur = champEnErreur;
  protected readonly aujourdhui = dateDuJour();
  protected readonly dateMinimale = DATE_MINIMALE;
}
