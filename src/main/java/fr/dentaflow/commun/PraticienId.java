package fr.dentaflow.commun;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifiant typé d'un praticien (ADR-0008).
 *
 * <p>Les autres modules, par exemple {@code odontogramme} ou {@code facturation}, référencent un praticien
 * par ce type, jamais par une relation JPA.
 *
 * @param valeur UUID version 7 du praticien
 */
public record PraticienId(UUID valeur) {

    public PraticienId {
        Objects.requireNonNull(valeur, "L'identifiant du praticien est obligatoire");
    }

    public static PraticienId nouveau() {
        return new PraticienId(Identifiants.nouveau());
    }

    @Override
    public String toString() {
        return valeur.toString();
    }
}
