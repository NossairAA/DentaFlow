package fr.dentaflow.patients.web;

import fr.dentaflow.patients.domaine.Patient;
import fr.dentaflow.patients.domaine.StatutPatient;
import java.time.LocalDate;
import java.util.UUID;

/** Ligne d'un résultat de recherche. Aucune coordonnée ni donnée médicale. */
record LignePatient(UUID id, String nom, String prenom, LocalDate dateNaissance, StatutPatient statut) {

    static LignePatient de(Patient patient) {
        return new LignePatient(
                patient.id(), patient.nom(), patient.prenom(), patient.dateNaissance(), patient.statut());
    }
}
