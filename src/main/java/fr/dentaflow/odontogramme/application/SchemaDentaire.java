package fr.dentaflow.odontogramme.application;

import fr.dentaflow.agenda.SeanceDeSoin;
import fr.dentaflow.odontogramme.domaine.ActeRealise;
import fr.dentaflow.odontogramme.domaine.Constat;
import fr.dentaflow.odontogramme.domaine.EtatDentaire;
import fr.dentaflow.odontogramme.domaine.NatureActe;
import fr.dentaflow.odontogramme.domaine.StatutConstat;
import fr.dentaflow.patients.ResumePatient;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Schéma dentaire d'un patient, tel que l'écran le lit en une seule consultation journalisée.
 *
 * @param patient identité courte du patient, sans donnée médicale
 * @param constats constats du patient, du plus récent au plus ancien
 * @param actes actes et annulations, du plus récent au plus ancien
 * @param seanceEnCours rendez-vous EN_COURS du patient, où des actes peuvent s'enregistrer
 */
public record SchemaDentaire(
        ResumePatient patient, List<Constat> constats, List<ActeRealise> actes, Optional<SeanceDeSoin> seanceEnCours) {

    /** Vrai si le dossier est archivé : tout est en lecture seule. */
    public boolean archive() {
        return patient.archive();
    }

    /**
     * État courant de chaque dent qui a au moins un constat validé : celui du dernier constat validé.
     * Une dent sans constat validé n'a pas d'état connu.
     */
    public Map<Integer, EtatDentaire> etats() {
        return constats.stream()
                .filter(constat -> constat.statut() == StatutConstat.VALIDE)
                .sorted(Comparator.comparing(Constat::traiteLe).thenComparing(Constat::id))
                .collect(Collectors.toMap(
                        constat -> constat.dent().valeur(), Constat::etat, (ancien, recent) -> recent, TreeMap::new));
    }

    /** Actes réalisés qu'une annulation neutralise. */
    public Set<UUID> actesAnnules() {
        return actes.stream()
                .filter(acte -> acte.nature() == NatureActe.ANNULATION)
                .map(ActeRealise::acteAnnuleId)
                .collect(Collectors.toSet());
    }
}
