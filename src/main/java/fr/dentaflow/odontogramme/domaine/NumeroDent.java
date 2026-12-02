package fr.dentaflow.odontogramme.domaine;

import fr.dentaflow.commun.RegleMetierException;

/**
 * Numéro d'une dent en notation FDI : le premier chiffre est le quadrant, le second la position
 * depuis le milieu de l'arcade. Quadrants 1 à 4 pour la denture permanente (8 dents chacun), 5 à 8
 * pour la denture temporaire (5 dents chacun).
 *
 * @param valeur numéro FDI, de 11 à 48 ou de 51 à 85
 */
public record NumeroDent(int valeur) {

    public NumeroDent {
        if (!valide(valeur)) {
            throw new RegleMetierException(
                    "ODONTOGRAMME_DENT_INVALIDE",
                    "Le numéro de dent suit la notation FDI : 11 à 48 pour la denture permanente, 51 à 85"
                            + " pour la denture temporaire.");
        }
    }

    /** Numéro saisi, ou {@code null} si aucune dent n'est indiquée. */
    public static NumeroDent ou(Integer saisie) {
        return saisie == null ? null : new NumeroDent(saisie);
    }

    static boolean valide(int valeur) {
        int quadrant = valeur / 10;
        int position = valeur % 10;
        boolean permanente = quadrant >= 1 && quadrant <= 4 && position >= 1 && position <= 8;
        boolean temporaire = quadrant >= 5 && quadrant <= 8 && position >= 1 && position <= 5;
        return permanente || temporaire;
    }

    public boolean temporaire() {
        return valeur >= 51;
    }
}
