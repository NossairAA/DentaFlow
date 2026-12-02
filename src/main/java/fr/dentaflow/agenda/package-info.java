/**
 * Praticiens, fauteuils, horaires et rendez-vous, avec anti double-réservation.
 *
 * <p>Le package racine est l'API publique du module : les événements du cycle de vie d'un
 * rendez-vous et les séances de soin lues par le schéma dentaire (ADR-0019). Ses sous-packages sont
 * internes. Le module lit l'utilisateur connecté et l'annuaire des
 * comptes par l'API publique d'{@code identite} (ADR-0016, ADR-0017).
 */
@ApplicationModule(
        displayName = "Agenda",
        allowedDependencies = {"patients", "identite", "audit", "commun"})
package fr.dentaflow.agenda;

import org.springframework.modulith.ApplicationModule;
