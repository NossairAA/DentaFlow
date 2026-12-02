package fr.dentaflow.catalogue.web;

import fr.dentaflow.catalogue.domaine.ActeCatalogue.NouveauTarif;
import fr.dentaflow.commun.Montant;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Tarif saisi, dans la création d'un acte ou dans {@code POST /api/v1/catalogue/actes/{id}/tarifs}.
 * La version lue de l'acte est exigée pour un ajout seulement.
 */
record DemandeTarif(
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2)
        BigDecimal montant,

        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2)
        BigDecimal baseRemboursement,

        @NotNull LocalDate debutValidite,
        Long version) {

    NouveauTarif enTarif() {
        return new NouveauTarif(Montant.de(montant), Montant.de(baseRemboursement), debutValidite);
    }
}
