package fr.dentaflow.facturation.domaine;

import fr.dentaflow.commun.Montant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Acte réalisé, tel que la facture le recopie.
 *
 * @param numeroDent dent en notation FDI, absente pour un acte qui ne porte pas sur une dent
 */
public record ActeAFacturer(
        UUID acteRealiseId,
        String code,
        String libelle,
        Integer numeroDent,
        LocalDate dateActe,
        Montant montant,
        Montant baseRemboursement) {

    public ActeAFacturer {
        Objects.requireNonNull(acteRealiseId, "L'acte est obligatoire");
        Objects.requireNonNull(code, "Le code est obligatoire");
        Objects.requireNonNull(libelle, "Le libellé est obligatoire");
        Objects.requireNonNull(dateActe, "La date de l'acte est obligatoire");
        Objects.requireNonNull(montant, "Le montant est obligatoire");
        Objects.requireNonNull(baseRemboursement, "La base de remboursement est obligatoire");
        if (montant.estNegatif() || baseRemboursement.estNegatif() || baseRemboursement.depasse(montant)) {
            throw new IllegalArgumentException("Montants d'acte incohérents pour " + code);
        }
    }
}
