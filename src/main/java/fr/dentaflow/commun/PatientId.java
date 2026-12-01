package fr.dentaflow.commun;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifiant typé d'un patient (ADR-0008).
 *
 * <p>Les autres modules référencent un patient par ce type, jamais par une relation JPA.
 *
 * @param valeur UUID version 7 du patient
 */
public record PatientId(UUID valeur) {

    public PatientId {
        Objects.requireNonNull(valeur, "L'identifiant du patient est obligatoire");
    }

    public static PatientId nouveau() {
        return new PatientId(Identifiants.nouveau());
    }

    @Override
    public String toString() {
        return valeur.toString();
    }
}
