package fr.dentaflow.patients.web;

import fr.dentaflow.patients.domaine.Patient;
import fr.dentaflow.patients.domaine.StatutPatient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Identité et coordonnées d'un patient, pour tous les rôles soignants et le secrétariat.
 *
 * <p>Ne contient aucune donnée médicale, quel que soit le rôle : le dossier médical est une
 * ressource distincte, réservée au dentiste et à l'assistant (ADR-0009).
 */
record FichePatient(
        UUID id,
        String nom,
        String prenom,
        LocalDate dateNaissance,
        String telephone,
        String courriel,
        String adresse,
        StatutPatient statut,
        Instant archiveLe,
        long version) {

    static FichePatient de(Patient patient) {
        return new FichePatient(
                patient.id(),
                patient.nom(),
                patient.prenom(),
                patient.dateNaissance(),
                patient.telephone(),
                patient.courriel(),
                patient.adresse(),
                patient.statut(),
                patient.archiveLe(),
                patient.version());
    }
}
