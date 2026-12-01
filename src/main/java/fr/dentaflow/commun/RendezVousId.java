package fr.dentaflow.commun;

import java.util.Objects;
import java.util.UUID;

/**
 * Identifiant typé d'un rendez-vous (ADR-0008).
 *
 * <p>Les autres modules, par exemple {@code odontogramme}, {@code facturation} ou {@code rappels},
 * référencent un rendez-vous par ce type, jamais par une relation JPA.
 *
 * @param valeur UUID version 7 du rendez-vous
 */
public record RendezVousId(UUID valeur) {

    public RendezVousId {
        Objects.requireNonNull(valeur, "L'identifiant du rendez-vous est obligatoire");
    }

    public static RendezVousId nouveau() {
        return new RendezVousId(Identifiants.nouveau());
    }

    @Override
    public String toString() {
        return valeur.toString();
    }
}
