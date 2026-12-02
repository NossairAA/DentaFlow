package fr.dentaflow.odontogramme.domaine;

/**
 * Cycle de vie d'un constat. Celui d'un assistant attend la validation d'un dentiste. Celui d'un
 * dentiste est validé d'office. Seul un constat validé fixe l'état de la dent.
 */
public enum StatutConstat {
    A_VALIDER,
    VALIDE,
    REJETE
}
