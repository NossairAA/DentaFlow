package fr.dentaflow.audit.domaine;

import java.util.List;
import java.util.Optional;

/**
 * Stockage du journal, en ajout seul : aucune méthode ne modifie ni ne supprime une entrée.
 */
public interface DepotJournal {

    /**
     * Sérialise les écritures du journal jusqu'à la fin de la transaction en cours, pour que deux
     * entrées ne se rattachent jamais au même maillon.
     */
    void verrouillerLaChaine();

    /** Dernière entrée validée, absente si le journal est vide. */
    Optional<Maillon> dernierMaillon();

    void ajouter(EntreeAudit entree);

    /** Entrées de la plus récente à la plus ancienne. */
    List<EntreeAudit> lirePage(int page, int taille);

    long compter();

    /** Entrées qui suivent le numéro donné, dans l'ordre de la chaîne. */
    List<EntreeAudit> lireApres(long numero, int limite);
}
