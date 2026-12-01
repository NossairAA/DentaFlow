package fr.dentaflow.patients.domaine;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Forme de recherche d'un texte : minuscules, sans accents, sans caractère spécial, espaces réduits.
 *
 * <p>« Élodie  D'Arc » devient « elodie d'arc ». Seuls les lettres, chiffres, espaces, traits
 * d'union et apostrophes sont conservés : la forme obtenue ne contient jamais de joker SQL.
 */
public final class Normalisation {

    private static final Pattern DIACRITIQUES = Pattern.compile("\\p{M}+");
    private static final Pattern NON_CONSERVES = Pattern.compile("[^a-z0-9 '-]");
    private static final Pattern ESPACES = Pattern.compile("\\s+");

    private Normalisation() {}

    public static String normaliser(String texte) {
        if (texte == null) {
            return "";
        }
        String sansAccents = DIACRITIQUES
                .matcher(Normalizer.normalize(texte, Normalizer.Form.NFD))
                .replaceAll("")
                .toLowerCase(Locale.ROOT)
                .replace('’', '\'');
        String conserve = NON_CONSERVES.matcher(sansAccents).replaceAll(" ");
        return ESPACES.matcher(conserve).replaceAll(" ").strip();
    }

    /** Texte saisi débarrassé des espaces superflus, ou {@code null} s'il est vide. */
    static String nettoyer(String texte) {
        if (texte == null) {
            return null;
        }
        String nettoye = ESPACES.matcher(texte).replaceAll(" ").strip();
        return nettoye.isEmpty() ? null : nettoye;
    }
}
