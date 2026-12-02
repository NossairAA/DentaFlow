package fr.dentaflow.odontogramme;

import fr.dentaflow.commun.Montant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Acte réalisé et non annulé, tel que la facture le recopie.
 *
 * @param acteRealiseId acte réalisé
 * @param code code fictif de l'acte, inspiré de la CCAM
 * @param libelle libellé figé le jour de l'acte
 * @param numeroDent dent en notation FDI, absente pour un acte qui ne porte pas sur une dent
 * @param montant tarif figé le jour de l'acte
 * @param baseRemboursement base fictive figée le jour de l'acte
 * @param dateActe jour de réalisation, dans le fuseau métier
 */
public record ActeFacturable(
        UUID acteRealiseId,
        String code,
        String libelle,
        Integer numeroDent,
        Montant montant,
        Montant baseRemboursement,
        LocalDate dateActe) {

    public ActeFacturable {
        Objects.requireNonNull(acteRealiseId, "L'acte est obligatoire");
        Objects.requireNonNull(code, "Le code est obligatoire");
        Objects.requireNonNull(libelle, "Le libellé est obligatoire");
        Objects.requireNonNull(montant, "Le montant est obligatoire");
        Objects.requireNonNull(baseRemboursement, "La base est obligatoire");
        Objects.requireNonNull(dateActe, "La date est obligatoire");
    }
}
