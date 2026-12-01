package fr.dentaflow.patients.domaine;

/** Cycle de vie d'un dossier : un dossier archivé est en lecture seule, le passage est définitif. */
public enum StatutPatient {
    ACTIF,
    ARCHIVE
}
