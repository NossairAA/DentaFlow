package fr.dentaflow.catalogue;

import fr.dentaflow.commun.Montant;

/**
 * Ce qu'un acte réalisé recopie du catalogue au moment où il est enregistré (ADR-0006).
 *
 * @param code code fictif de l'acte, inspiré de la CCAM
 * @param porteSurDent vrai si l'acte exige un numéro de dent FDI
 * @param invasif vrai si l'acte exige un consentement du patient
 * @param baseRemboursement base fictive sur laquelle s'applique le taux de prise en charge
 */
public record TarifEnVigueur(
        String code,
        String libelle,
        boolean porteSurDent,
        boolean invasif,
        Montant montant,
        Montant baseRemboursement) {}
