package fr.dentaflow.identite.domaine;

import fr.dentaflow.commun.RegleMetierException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Identifiant de connexion, normalisé en minuscules et sans espaces autour.
 *
 * <p>De 3 à 50 caractères : lettres minuscules non accentuées, chiffres, point, tiret et tiret bas,
 * en commençant par une lettre ou un chiffre. La même règle est vérifiée par PostgreSQL.
 *
 * @param valeur identifiant normalisé
 */
public record IdentifiantConnexion(String valeur) {

    private static final Pattern FORMAT = Pattern.compile("[a-z0-9][a-z0-9._-]{2,49}");

    public IdentifiantConnexion {
        if (valeur == null || !FORMAT.matcher(valeur).matches()) {
            throw new RegleMetierException(
                    "IDENTITE_IDENTIFIANT_INVALIDE",
                    "L'identifiant doit contenir de 3 à 50 caractères : lettres minuscules, chiffres, point,"
                            + " tiret ou tiret bas.");
        }
    }

    /** Normalise une saisie, puis la valide. */
    public static IdentifiantConnexion de(String saisie) {
        return new IdentifiantConnexion(normaliser(saisie));
    }

    /** Normalise une saisie de connexion sans lever d'erreur : vide si elle ne peut pas être un identifiant. */
    public static Optional<IdentifiantConnexion> lire(String saisie) {
        String normalise = normaliser(saisie);
        return normalise != null && FORMAT.matcher(normalise).matches()
                ? Optional.of(new IdentifiantConnexion(normalise))
                : Optional.empty();
    }

    private static String normaliser(String saisie) {
        return saisie == null ? null : saisie.strip().toLowerCase(Locale.ROOT);
    }
}
