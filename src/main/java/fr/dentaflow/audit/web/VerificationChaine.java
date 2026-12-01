package fr.dentaflow.audit.web;

import fr.dentaflow.audit.domaine.ResultatVerification;
import fr.dentaflow.audit.domaine.VerificateurChaine.Anomalie;
import java.time.Instant;

/**
 * Résultat d'une vérification de la chaîne, horodaté.
 *
 * @param numeroEnDefaut première entrée fautive, absente si la chaîne est intègre
 * @param anomalie nature de l'anomalie, absente si la chaîne est intègre
 */
record VerificationChaine(
        boolean integre, long entreesVerifiees, Long numeroEnDefaut, Anomalie anomalie, Instant verifieeLe) {

    static VerificationChaine de(ResultatVerification resultat, Instant maintenant) {
        return new VerificationChaine(
                resultat.integre(),
                resultat.entreesVerifiees(),
                resultat.numeroEnDefaut(),
                resultat.anomalie(),
                maintenant);
    }
}
