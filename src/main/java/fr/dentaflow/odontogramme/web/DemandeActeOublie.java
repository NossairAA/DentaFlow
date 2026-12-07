package fr.dentaflow.odontogramme.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Corps de l'ajout d'un acte oublié à un rendez-vous terminé. Le tarif n'est jamais fourni par le
 * client : il est lu dans le catalogue au jour du soin (ADR-0021).
 *
 * @param code code de l'acte dans le catalogue
 * @param numeroDent dent en notation FDI, absente pour un acte qui ne porte pas sur une dent
 * @param faces faces concernées, par exemple {@code ["M", "O"]}
 * @param motif raison de l'ajout après la séance, obligatoire
 */
record DemandeActeOublie(
        @NotBlank @Size(max = 7) String code,
        Integer numeroDent,
        @Size(max = 5) List<String> faces,
        @NotBlank @Size(max = 300) String motif) {}
