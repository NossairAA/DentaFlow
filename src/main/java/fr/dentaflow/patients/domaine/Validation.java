package fr.dentaflow.patients.domaine;

import fr.dentaflow.commun.RegleMetierException;
import java.time.LocalDate;

/** Contrôles des saisies du dossier, répétés dans le domaine même si la couche web les fait déjà. */
final class Validation {

    static final LocalDate DATE_MINIMALE = LocalDate.of(1900, 1, 1);

    private Validation() {}

    /** Texte obligatoire, nettoyé de ses espaces superflus, de longueur bornée. */
    static String texte(String saisie, int longueurMaximale, String code, String libelle) {
        String nettoye = Normalisation.nettoyer(saisie);
        if (nettoye == null || nettoye.length() > longueurMaximale) {
            throw new RegleMetierException(
                    code, libelle + " est obligatoire et ne dépasse pas " + longueurMaximale + " caractères.");
        }
        return nettoye;
    }

    /** Texte facultatif : {@code null} s'il est vide, refusé s'il est trop long. */
    static String texteFacultatif(String saisie, int longueurMaximale, String code, String libelle) {
        String nettoye = Normalisation.nettoyer(saisie);
        if (nettoye != null && nettoye.length() > longueurMaximale) {
            throw new RegleMetierException(code, libelle + " ne dépasse pas " + longueurMaximale + " caractères.");
        }
        return nettoye;
    }

    /** Date passée ou du jour, postérieure au 1er janvier 1900. */
    static LocalDate datePassee(LocalDate date, LocalDate aujourdhui, String code, String libelle) {
        if (date == null || date.isAfter(aujourdhui) || date.isBefore(DATE_MINIMALE)) {
            throw new RegleMetierException(
                    code, libelle + " est obligatoire, ne peut pas être dans le futur ni avant 1900.");
        }
        return date;
    }
}
