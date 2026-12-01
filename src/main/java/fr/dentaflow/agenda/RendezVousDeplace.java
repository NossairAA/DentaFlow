package fr.dentaflow.agenda;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RendezVousId;
import java.time.Instant;
import java.util.Objects;

/**
 * Un rendez-vous PLANIFIE a changé de créneau, de praticien ou de fauteuil. Version 1. Consommateur
 * prévu : {@code rappels} (F-008).
 *
 * @param rendezVousId rendez-vous déplacé
 * @param patientId patient reçu
 * @param praticienId praticien qui reçoit désormais
 * @param ancienDebut début avant le déplacement
 * @param debut nouveau début
 * @param fin nouvelle fin, exclue
 */
public record RendezVousDeplace(
        RendezVousId rendezVousId,
        PatientId patientId,
        PraticienId praticienId,
        Instant ancienDebut,
        Instant debut,
        Instant fin) {

    public RendezVousDeplace {
        Objects.requireNonNull(rendezVousId, "Le rendez-vous est obligatoire");
        Objects.requireNonNull(patientId, "Le patient est obligatoire");
        Objects.requireNonNull(praticienId, "Le praticien est obligatoire");
        Objects.requireNonNull(ancienDebut, "L'ancien début est obligatoire");
        Objects.requireNonNull(debut, "Le début est obligatoire");
        Objects.requireNonNull(fin, "La fin est obligatoire");
    }
}
