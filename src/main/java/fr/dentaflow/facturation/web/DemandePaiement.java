package fr.dentaflow.facturation.web;

import fr.dentaflow.facturation.domaine.ModePaiement;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Corps de {@code POST /api/v1/factures/{id}/paiements}, avec l'en-tête {@code Idempotency-Key}. */
record DemandePaiement(
        @NotNull @Positive @Digits(integer = 10, fraction = 2)
        BigDecimal montant,

        @NotNull ModePaiement mode) {}
