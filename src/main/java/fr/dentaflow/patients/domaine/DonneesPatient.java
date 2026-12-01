package fr.dentaflow.patients.domaine;

import java.time.LocalDate;

/**
 * Identité et coordonnées saisies pour un patient, avant contrôle par le domaine.
 *
 * @param nom nom de famille
 * @param prenom prénom
 * @param dateNaissance date de naissance
 * @param telephone téléphone, facultatif
 * @param courriel adresse électronique, facultative
 * @param adresse adresse postale, facultative
 */
public record DonneesPatient(
        String nom, String prenom, LocalDate dateNaissance, String telephone, String courriel, String adresse) {}
