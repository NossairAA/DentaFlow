package fr.dentaflow.facturation.web;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Corps de {@code POST /api/v1/factures/{id}/avoirs}. Le motif est contrôlé par le domaine. */
record DemandeAvoir(
        @NotNull @Positive @Digits(integer = 10, fraction = 2)
        BigDecimal montant,

        String motif) {}
