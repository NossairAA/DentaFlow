package fr.dentaflow.catalogue.domaine;

import fr.dentaflow.commun.ConflitMetierException;

/** Verrou optimiste des modifications : la version lue par l'utilisateur doit être la version courante. */
final class Versions {

    private Versions() {}

    static void verifier(long versionLue, long versionCourante) {
        if (versionLue != versionCourante) {
            throw new ConflitMetierException(
                    "MODIFICATION_CONCURRENTE", "La donnée a été modifiée entre-temps. Rechargez-la puis réessayez.");
        }
    }
}
