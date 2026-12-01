package fr.dentaflow.identite;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Lecture des comptes par les autres modules, par exemple l'agenda qui rattache un praticien à un
 * compte dentiste (ADR-0017).
 *
 * <p>En lecture seule. Ne renvoie ni empreinte, ni secret, ni état de sécurité.
 */
public interface AnnuaireComptes {

    /** Compte identifié, vide s'il n'existe pas. */
    Optional<FicheCompte> compte(UUID id);

    /** Comptes actifs du rôle donné, triés par nom affiché. */
    List<FicheCompte> comptesActifs(Role role);
}
