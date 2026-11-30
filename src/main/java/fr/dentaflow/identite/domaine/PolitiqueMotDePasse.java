package fr.dentaflow.identite.domaine;

import fr.dentaflow.commun.RegleMetierException;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Règles de choix d'un mot de passe, inspirées des recommandations de l'ANSSI et de la CNIL.
 *
 * <ul>
 *   <li>De 12 à 128 caractères. Tous les caractères Unicode sont acceptés, aucune composition
 *       imposée.
 *   <li>Refus des mots de passe courants, y compris un mot courant entouré de chiffres ou de symboles
 *       ({@code Azerty123456!}).
 *   <li>Refus des mots de passe trop répétitifs, avec moins de cinq caractères différents.
 *   <li>Refus d'un mot de passe qui contient l'identifiant de connexion.
 * </ul>
 */
public final class PolitiqueMotDePasse {

    public static final int LONGUEUR_MINIMALE = 12;
    public static final int LONGUEUR_MAXIMALE = 128;
    static final int CARACTERES_DIFFERENTS_MINIMUM = 5;

    private final Set<String> motsCourants;

    /** @param motsCourants mots de passe et mots de base refusés, comparés en minuscules */
    public PolitiqueMotDePasse(Set<String> motsCourants) {
        this.motsCourants = motsCourants.stream()
                .map(mot -> mot.strip().toLowerCase(Locale.ROOT))
                .filter(mot -> !mot.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Vérifie un mot de passe choisi pour un compte.
     *
     * @throws RegleMetierException si une règle n'est pas respectée
     */
    public void verifier(String motDePasse, IdentifiantConnexion identifiant) {
        Objects.requireNonNull(identifiant, "L'identifiant est obligatoire");
        int longueur = motDePasse == null ? 0 : motDePasse.codePointCount(0, motDePasse.length());
        if (longueur < LONGUEUR_MINIMALE) {
            throw new RegleMetierException(
                    "IDENTITE_MOT_DE_PASSE_TROP_COURT",
                    "Le mot de passe doit contenir au moins " + LONGUEUR_MINIMALE + " caractères.");
        }
        if (longueur > LONGUEUR_MAXIMALE) {
            throw new RegleMetierException(
                    "IDENTITE_MOT_DE_PASSE_TROP_LONG",
                    "Le mot de passe doit contenir au plus " + LONGUEUR_MAXIMALE + " caractères.");
        }
        String minuscules = motDePasse.toLowerCase(Locale.ROOT);
        if (minuscules.contains(identifiant.valeur())) {
            throw new RegleMetierException(
                    "IDENTITE_MOT_DE_PASSE_CONTIENT_IDENTIFIANT",
                    "Le mot de passe ne doit pas contenir l'identifiant.");
        }
        if (estCourant(minuscules) || estRepetitif(minuscules)) {
            throw new RegleMetierException(
                    "IDENTITE_MOT_DE_PASSE_COURANT",
                    "Ce mot de passe est trop courant ou trop prévisible. Choisissez une phrase de passe plus"
                            + " personnelle.");
        }
    }

    private boolean estCourant(String minuscules) {
        String lettresSeules = minuscules
                .codePoints()
                .filter(Character::isLetter)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
        return motsCourants.contains(minuscules) || motsCourants.contains(lettresSeules);
    }

    private static boolean estRepetitif(String minuscules) {
        return minuscules.codePoints().distinct().count() < CARACTERES_DIFFERENTS_MINIMUM;
    }
}
