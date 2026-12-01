package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.domaine.CauseAnnulation;
import fr.dentaflow.agenda.domaine.MotifRendezVous;
import fr.dentaflow.agenda.domaine.RendezVous;
import fr.dentaflow.agenda.domaine.StatutRendezVous;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.patients.ResumePatient;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Rendez-vous tel que l'API l'expose. Les heures sont données en instant et en heure du cabinet.
 *
 * @param patient identité courte du patient, absente dans la liste des rendez-vous d'un patient
 */
record RendezVousVue(
        UUID id,
        PatientCourt patient,
        UUID praticienId,
        UUID fauteuilId,
        Instant debut,
        Instant fin,
        LocalDateTime debutLocal,
        LocalDateTime finLocal,
        long dureeMinutes,
        MotifRendezVous motif,
        StatutRendezVous statut,
        CauseAnnulation causeAnnulation,
        String annuleParNom,
        long version) {

    static RendezVousVue de(RendezVous rdv, ResumePatient patient) {
        return new RendezVousVue(
                rdv.id(),
                patient == null ? null : PatientCourt.de(patient),
                rdv.praticienId().valeur(),
                rdv.fauteuilId(),
                rdv.debut(),
                rdv.fin(),
                LocalDateTime.ofInstant(rdv.debut(), Temps.FUSEAU_METIER),
                LocalDateTime.ofInstant(rdv.fin(), Temps.FUSEAU_METIER),
                rdv.creneau().dureeMinutes(),
                rdv.motif(),
                rdv.statut(),
                rdv.causeAnnulation(),
                rdv.annuleParNom(),
                rdv.version());
    }

    /** Identité courte du patient, sans donnée médicale. */
    record PatientCourt(UUID id, String nom, String prenom) {

        static PatientCourt de(ResumePatient resume) {
            return new PatientCourt(resume.id().valeur(), resume.nom(), resume.prenom());
        }
    }
}
