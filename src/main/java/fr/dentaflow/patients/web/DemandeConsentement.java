package fr.dentaflow.patients.web;

import fr.dentaflow.patients.domaine.ObjetConsentement;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** Corps de l'enregistrement d'un consentement signé. */
record DemandeConsentement(
        @NotNull ObjetConsentement objet, @NotNull LocalDate dateSignature) {}
