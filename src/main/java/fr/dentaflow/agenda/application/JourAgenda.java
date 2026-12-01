package fr.dentaflow.agenda.application;

import fr.dentaflow.agenda.domaine.RendezVous;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.patients.ResumePatient;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Rendez-vous d'un jour du cabinet, avec l'identité courte de leurs patients.
 *
 * @param jour jour consulté, en heure de Paris
 * @param rendezVous rendez-vous qui commencent ce jour-là, tous statuts confondus, triés par heure
 * @param patients identité courte des patients concernés
 */
public record JourAgenda(LocalDate jour, List<RendezVous> rendezVous, Map<PatientId, ResumePatient> patients) {

    public JourAgenda {
        rendezVous = List.copyOf(rendezVous);
        patients = Map.copyOf(patients);
    }
}
