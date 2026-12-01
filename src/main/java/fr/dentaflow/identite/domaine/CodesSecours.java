package fr.dentaflow.identite.domaine;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Codes de secours de la double authentification (ADR-0014).
 *
 * <p>Dix codes de dix caractères de l'alphabet de Crockford, environ 50 bits chacun, présentés en
 * deux groupes de cinq ({@code 7K3QD-M9XAP}). À la saisie, la casse, les espaces et les tirets sont
 * ignorés, et les caractères ambigus sont corrigés comme le prévoit Crockford : {@code O} vaut
 * {@code 0}, {@code I} et {@code L} valent {@code 1}.
 */
public final class CodesSecours {

    public static final int NOMBRE = 10;
    static final int LONGUEUR = 10;
    private static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

    private CodesSecours() {}

    /** Nouveaux codes, au format d'affichage. */
    public static List<String> generer(SecureRandom aleatoire) {
        List<String> codes = new ArrayList<>(NOMBRE);
        while (codes.size() < NOMBRE) {
            StringBuilder code = new StringBuilder(LONGUEUR + 1);
            for (int i = 0; i < LONGUEUR; i++) {
                if (i == LONGUEUR / 2) {
                    code.append('-');
                }
                code.append(ALPHABET.charAt(aleatoire.nextInt(ALPHABET.length())));
            }
            if (!codes.contains(code.toString())) {
                codes.add(code.toString());
            }
        }
        return List.copyOf(codes);
    }

    /**
     * Forme canonique d'un code saisi, celle qui est hachée.
     *
     * @return vide si le texte ne peut pas être un code de secours
     */
    public static Optional<String> normaliser(String saisi) {
        if (saisi == null) {
            return Optional.empty();
        }
        String nettoye = saisi.replaceAll("[\\s-]", "")
                .toUpperCase(Locale.ROOT)
                .replace('O', '0')
                .replace('I', '1')
                .replace('L', '1');
        if (nettoye.length() != LONGUEUR || nettoye.chars().anyMatch(caractere -> ALPHABET.indexOf(caractere) < 0)) {
            return Optional.empty();
        }
        return Optional.of(nettoye);
    }
}
