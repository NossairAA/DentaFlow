package fr.dentaflow.facturation.domaine;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;

/** Forme de recherche d'un nom : minuscules, sans accent ni espace autour. */
public final class Normalisation {

    private Normalisation() {}

    public static String normaliser(String texte) {
        Objects.requireNonNull(texte, "Le texte à normaliser est obligatoire");
        return Normalizer.normalize(texte.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
    }
}
