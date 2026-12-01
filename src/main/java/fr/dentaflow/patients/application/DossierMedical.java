package fr.dentaflow.patients.application;

import fr.dentaflow.patients.domaine.Allergie;
import fr.dentaflow.patients.domaine.Antecedent;
import fr.dentaflow.patients.domaine.Consentement;
import java.util.List;

/**
 * Données médicales d'un patient, y compris les entrées retirées et les consentements révoqués.
 *
 * @param antecedents antécédents, du plus récent au plus ancien
 * @param allergies allergies, de la plus récente à la plus ancienne
 * @param consentements consentements, du plus récemment signé au plus ancien
 */
public record DossierMedical(List<Antecedent> antecedents, List<Allergie> allergies, List<Consentement> consentements) {

    public DossierMedical {
        antecedents = List.copyOf(antecedents);
        allergies = List.copyOf(allergies);
        consentements = List.copyOf(consentements);
    }
}
