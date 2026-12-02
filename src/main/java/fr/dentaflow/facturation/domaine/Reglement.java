package fr.dentaflow.facturation.domaine;

import fr.dentaflow.commun.Montant;
import java.util.Objects;

/**
 * Situation de règlement d'une facture. Le reste dû vaut la part patient, moins les paiements, moins
 * les avoirs. Il n'est jamais négatif : un paiement et un avoir sont plafonnés au reste dû (ADR-0020).
 *
 * @param partPatient montant total moins la part prise en charge, figée à l'émission
 * @param paiements somme des paiements reçus
 * @param avoirs somme des avoirs émis
 */
public record Reglement(Montant partPatient, Montant paiements, Montant avoirs) {

    public Reglement {
        Objects.requireNonNull(partPatient, "La part patient est obligatoire");
        Objects.requireNonNull(paiements, "Les paiements sont obligatoires");
        Objects.requireNonNull(avoirs, "Les avoirs sont obligatoires");
        if (partPatient.estNegatif() || paiements.estNegatif() || avoirs.estNegatif()) {
            throw new IllegalArgumentException("Les montants d'un règlement ne sont jamais négatifs");
        }
        if (paiements.plus(avoirs).depasse(partPatient)) {
            throw new IllegalArgumentException("Les paiements et les avoirs dépassent la part patient");
        }
    }

    public Montant resteDu() {
        return partPatient.moins(paiements).moins(avoirs);
    }

    public EtatReglement etat() {
        if (resteDu().estNul()) {
            return EtatReglement.SOLDEE;
        }
        return paiements.estNul() ? EtatReglement.EMISE : EtatReglement.PARTIELLEMENT_PAYEE;
    }
}
