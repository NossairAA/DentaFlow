package fr.dentaflow.odontogramme.domaine;

import fr.dentaflow.commun.RegleMetierException;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Ensemble de faces, écrit dans l'ordre usuel, par exemple {@code MOD}. */
public final class Faces {

    private Faces() {}

    /**
     * Faces saisies, sans doublon, dans l'ordre usuel, ou {@code null} si aucune n'est indiquée.
     *
     * @throws RegleMetierException si une face n'est pas M, O, D, V ou L
     */
    public static String normaliser(Collection<String> saisies) {
        if (saisies == null || saisies.isEmpty()) {
            return null;
        }
        Set<Face> faces = EnumSet.noneOf(Face.class);
        for (String saisie : saisies) {
            faces.add(lire(saisie));
        }
        return faces.stream().map(Face::name).collect(Collectors.joining());
    }

    private static Face lire(String saisie) {
        String lettre = saisie == null ? "" : saisie.strip().toUpperCase(Locale.ROOT);
        for (Face face : Face.values()) {
            if (face.name().equals(lettre)) {
                return face;
            }
        }
        throw new RegleMetierException(
                "ODONTOGRAMME_FACE_INVALIDE",
                "Une face est M (mésiale), O (occlusale), D (distale), V (vestibulaire) ou L (linguale).");
    }
}
