package fr.dentaflow.audit.domaine;

/**
 * Vérifie la chaîne du journal, entrée par entrée, dans l'ordre des numéros.
 *
 * <p>Trois anomalies sont détectées, à la première entrée fautive :
 *
 * <ul>
 *   <li>{@link Anomalie#NUMERO_INATTENDU} : une entrée manque ou a été insérée, la suite des
 *       numéros n'est pas continue depuis 1.
 *   <li>{@link Anomalie#CHAINAGE_ROMPU} : l'empreinte précédente stockée ne correspond pas à
 *       l'empreinte de l'entrée qui précède.
 *   <li>{@link Anomalie#CONTENU_ALTERE} : l'empreinte recalculée ne correspond pas à l'empreinte
 *       stockée, un champ a été modifié.
 * </ul>
 *
 * <p>Limite : la suppression des dernières entrées de la chaîne n'est pas détectable par le
 * chaînage seul.
 */
public final class VerificateurChaine {

    /** Nature de l'anomalie trouvée. */
    public enum Anomalie {
        NUMERO_INATTENDU,
        CHAINAGE_ROMPU,
        CONTENU_ALTERE
    }

    private Maillon dernier = Maillon.ORIGINE;
    private long entreesVerifiees;
    private Long numeroEnDefaut;
    private Anomalie anomalie;

    /**
     * Vérifie l'entrée suivante. Sans effet une fois une anomalie trouvée.
     *
     * @return vrai tant que la chaîne est intègre
     */
    public boolean verifier(EntreeAudit entree) {
        if (anomalie != null) {
            return false;
        }
        Anomalie trouvee = controler(entree);
        if (trouvee != null) {
            anomalie = trouvee;
            numeroEnDefaut = entree.numero();
            return false;
        }
        dernier = entree.maillon();
        entreesVerifiees++;
        return true;
    }

    /** Dernier maillon vérifié, à partir duquel lire la suite. */
    public Maillon dernier() {
        return dernier;
    }

    public ResultatVerification resultat() {
        return new ResultatVerification(anomalie == null, entreesVerifiees, numeroEnDefaut, anomalie);
    }

    private Anomalie controler(EntreeAudit entree) {
        if (entree.numero() != dernier.numero() + 1) {
            return Anomalie.NUMERO_INATTENDU;
        }
        if (!entree.empreintePrecedente().equals(dernier.empreinte())) {
            return Anomalie.CHAINAGE_ROMPU;
        }
        if (!entree.empreinteRecalculee().equals(entree.empreinte())) {
            return Anomalie.CONTENU_ALTERE;
        }
        return null;
    }
}
