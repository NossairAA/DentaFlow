package fr.dentaflow.catalogue;

import java.time.LocalDate;
import java.util.Optional;

/**
 * API publique du module {@code catalogue} pour les autres modules, par exemple le schéma dentaire
 * qui fige le tarif d'un acte réalisé (ADR-0006).
 *
 * <p>Le catalogue ne contient aucune donnée de patient : sa lecture n'est pas journalisée.
 */
public interface CatalogueActes {

    /**
     * Tarif d'un acte actif applicable à une date.
     *
     * @param code code de l'acte, par exemple {@code DFCO001}
     * @param date date de réalisation de l'acte, dans le fuseau métier
     * @return vide si le code est inconnu, si l'acte est désactivé ou s'il n'a pas de tarif à cette date
     */
    Optional<TarifEnVigueur> tarifEnVigueur(String code, LocalDate date);
}
