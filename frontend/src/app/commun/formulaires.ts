import { AbstractControl } from '@angular/forms';

/**
 * Vrai quand le champ doit afficher son erreur : invalide et déjà quitté, ou formulaire soumis
 * (la soumission marque tous les champs comme touchés). Pas d'erreur pendant la première saisie.
 */
export function champEnErreur(controle: AbstractControl | null | undefined): boolean {
  return !!controle && controle.invalid && controle.touched;
}

/** Place le focus sur le premier champ invalide du conteneur, pour corriger sans le chercher. */
export function focaliserPremierChampInvalide(conteneur: HTMLElement | null | undefined): void {
  conteneur
    ?.querySelector<HTMLElement>('input.ng-invalid, select.ng-invalid, textarea.ng-invalid')
    ?.focus();
}

/** Date du jour au format des champs `date` (AAAA-MM-JJ), dans le fuseau du navigateur. */
export function dateDuJour(reference: Date = new Date()): string {
  const mois = String(reference.getMonth() + 1).padStart(2, '0');
  const jour = String(reference.getDate()).padStart(2, '0');
  return `${reference.getFullYear()}-${mois}-${jour}`;
}
