package fr.dentaflow.odontogramme.domaine;

import fr.dentaflow.commun.RegleMetierException;

/** Contrôle des textes libres du module : commentaire d'un constat, motif d'un rejet ou d'une annulation. */
final class Textes {

    static final int LONGUEUR_MAXIMALE = 300;
    static final int LONGUEUR_MINIMALE_MOTIF = 3;

    private Textes() {}

    /** Commentaire facultatif, sans espaces autour, {@code null} s'il est vide. */
    static String commentaire(String saisie) {
        if (saisie == null || saisie.isBlank()) {
            return null;
        }
        String texte = saisie.strip();
        if (texte.length() > LONGUEUR_MAXIMALE) {
            throw new RegleMetierException(
                    "ODONTOGRAMME_COMMENTAIRE_TROP_LONG", "Le commentaire compte au plus 300 caractères.");
        }
        return texte;
    }

    /** Motif obligatoire d'un rejet ou d'une annulation. */
    static String motif(String saisie) {
        String texte = saisie == null ? "" : saisie.strip();
        if (texte.length() < LONGUEUR_MINIMALE_MOTIF || texte.length() > LONGUEUR_MAXIMALE) {
            throw new RegleMetierException("ODONTOGRAMME_MOTIF_INVALIDE", "Le motif compte de 3 à 300 caractères.");
        }
        return texte;
    }
}
