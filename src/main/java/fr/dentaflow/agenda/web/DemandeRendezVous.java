package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.domaine.MotifRendezVous;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Corps de {@code POST /api/v1/agenda/rendez-vous} et de {@code PUT /api/v1/agenda/rendez-vous/{id}}.
 *
 * <p>Le début est en heure du cabinet (Paris), sans fuseau. Le patient est exigé pour une prise
 * seulement : un déplacement garde son patient. La version est exigée pour un déplacement seulement.
 */
record DemandeRendezVous(
        UUID patientId,
        @NotNull UUID praticienId,
        @NotNull UUID fauteuilId,
        @NotNull LocalDateTime debut,
        @NotNull Integer dureeMinutes,
        @NotNull MotifRendezVous motif,
        Long version) {}
