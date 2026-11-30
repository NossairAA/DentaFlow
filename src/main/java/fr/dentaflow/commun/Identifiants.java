package fr.dentaflow.commun;

import com.fasterxml.uuid.Generators;
import com.fasterxml.uuid.impl.TimeBasedEpochGenerator;
import java.util.UUID;

/**
 * Génère les identifiants de toutes les entités : UUID version 7 (RFC 9562).
 *
 * <p>Non devinables comme une séquence, et triés dans le temps, ce qui ménage les index. Voir
 * l'ADR-0008.
 */
public final class Identifiants {

    private static final TimeBasedEpochGenerator GENERATEUR = Generators.timeBasedEpochGenerator();

    private Identifiants() {}

    public static UUID nouveau() {
        return GENERATEUR.generate();
    }
}
