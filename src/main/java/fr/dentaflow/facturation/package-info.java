/**
 * Factures immuables, avoirs, paiements partiels et reste à charge.
 *
 * <p>Le package racine est l'API publique du module. Ses sous-packages sont internes. Une facture est
 * émise à la réception de {@code RendezVousTermine}, à partir des actes lus par l'API du schéma
 * dentaire (ADR-0006, ADR-0007, ADR-0020). Aucun module ne dépend de la facturation.
 */
@ApplicationModule(
        displayName = "Facturation",
        allowedDependencies = {"agenda", "odontogramme", "patients", "identite", "audit", "commun"})
package fr.dentaflow.facturation;

import org.springframework.modulith.ApplicationModule;
