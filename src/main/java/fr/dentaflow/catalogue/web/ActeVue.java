package fr.dentaflow.catalogue.web;

import fr.dentaflow.catalogue.domaine.ActeCatalogue;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Acte du catalogue tel que l'API l'expose, avec tout l'historique de ses tarifs.
 *
 * @param tarifEnVigueur tarif applicable aujourd'hui, absent si le premier tarif n'a pas commencé
 * @param tarifs tarifs du plus ancien au plus récent
 */
record ActeVue(
        UUID id,
        String code,
        String libelle,
        boolean porteSurDent,
        boolean invasif,
        boolean actif,
        long version,
        TarifVue tarifEnVigueur,
        List<TarifVue> tarifs) {

    static ActeVue de(ActeCatalogue acte, LocalDate aujourdhui) {
        return new ActeVue(
                acte.id(),
                acte.code(),
                acte.libelle(),
                acte.porteSurDent(),
                acte.invasif(),
                acte.actif(),
                acte.version(),
                acte.tarifValableLe(aujourdhui)
                        .map(tarif -> TarifVue.de(tarif, aujourdhui))
                        .orElse(null),
                acte.tarifs().stream()
                        .map(tarif -> TarifVue.de(tarif, aujourdhui))
                        .toList());
    }
}
