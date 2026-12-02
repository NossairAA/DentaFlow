package fr.dentaflow.catalogue.web;

import fr.dentaflow.catalogue.domaine.PeriodeTarif;
import fr.dentaflow.catalogue.domaine.TarifActe;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Tarif tel que l'API l'expose, avec sa position par rapport à aujourd'hui.
 *
 * @param finValidite dernier jour de validité inclus, absent pour un tarif sans date de fin
 */
record TarifVue(
        UUID id,
        BigDecimal montant,
        BigDecimal baseRemboursement,
        LocalDate debutValidite,
        LocalDate finValidite,
        PeriodeTarif periode) {

    static TarifVue de(TarifActe tarif, LocalDate aujourdhui) {
        return new TarifVue(
                tarif.id(),
                tarif.montant().valeur(),
                tarif.baseRemboursement().valeur(),
                tarif.debutValidite(),
                tarif.finValidite(),
                tarif.periodeAu(aujourdhui));
    }
}
