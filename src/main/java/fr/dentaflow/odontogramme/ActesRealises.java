package fr.dentaflow.odontogramme;

import fr.dentaflow.commun.RendezVousId;
import java.util.List;

/**
 * API publique du schéma dentaire pour les autres modules, par exemple la facturation qui crée la
 * facture d'un rendez-vous terminé à partir des actes réalisés (ADR-0006).
 *
 * <p>Elle n'écrit pas dans le journal d'audit : le module appelant journalise l'accès qu'il expose.
 */
public interface ActesRealises {

    /**
     * Actes réalisés pendant le rendez-vous et non annulés, à leur tarif figé, dans l'ordre
     * d'enregistrement. Vide si aucun acte n'a été enregistré : pas d'acte, pas de facture.
     */
    List<ActeFacturable> facturables(RendezVousId rendezVousId);
}
