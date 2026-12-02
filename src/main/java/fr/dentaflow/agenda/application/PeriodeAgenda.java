package fr.dentaflow.agenda.application;

import fr.dentaflow.agenda.domaine.RendezVous;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.patients.ResumePatient;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Rendez-vous d'une période du cabinet, d'un jour à une semaine, avec l'identité courte de leurs
 * patients.
 *
 * @param du premier jour consulté, en heure de Paris
 * @param au dernier jour consulté, inclus
 * @param rendezVous rendez-vous qui commencent dans la période, tous statuts confondus, triés par heure
 * @param patients identité courte des patients concernés
 */
public record PeriodeAgenda(
        LocalDate du, LocalDate au, List<RendezVous> rendezVous, Map<PatientId, ResumePatient> patients) {

    public PeriodeAgenda {
        rendezVous = List.copyOf(rendezVous);
        patients = Map.copyOf(patients);
    }
}
