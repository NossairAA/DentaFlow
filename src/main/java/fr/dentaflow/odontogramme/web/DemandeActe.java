package fr.dentaflow.odontogramme.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Corps de l'enregistrement d'un acte réalisé. Le tarif n'est jamais fourni par le client : il est
 * lu dans le catalogue au jour de l'acte.
 *
 * @param rendezVousId rendez-vous EN_COURS du patient
 * @param code code de l'acte dans le catalogue
 * @param numeroDent dent en notation FDI, absente pour un acte qui ne porte pas sur une dent
 * @param faces faces concernées, par exemple {@code ["M", "O"]}
 */
record DemandeActe(
        @NotNull UUID rendezVousId,
        @NotBlank @Size(max = 7) String code,
        Integer numeroDent,
        @Size(max = 5) List<String> faces) {}
