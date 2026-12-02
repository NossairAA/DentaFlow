package fr.dentaflow.catalogue.application;

import fr.dentaflow.catalogue.CatalogueActes;
import fr.dentaflow.catalogue.TarifEnVigueur;
import fr.dentaflow.catalogue.domaine.ActeCatalogue;
import fr.dentaflow.catalogue.domaine.ActeCatalogueRepository;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implémentation de l'API publique du catalogue pour les autres modules. */
@Service
@Transactional(readOnly = true)
class ServiceCatalogueActes implements CatalogueActes {

    private final ActeCatalogueRepository actes;

    ServiceCatalogueActes(ActeCatalogueRepository actes) {
        this.actes = actes;
    }

    @Override
    public Optional<TarifEnVigueur> tarifEnVigueur(String code, LocalDate date) {
        Objects.requireNonNull(date, "La date est obligatoire");
        if (code == null) {
            return Optional.empty();
        }
        return actes.findByCode(code.strip().toUpperCase(Locale.ROOT))
                .filter(ActeCatalogue::actif)
                .flatMap(acte -> acte.tarifValableLe(date)
                        .map(tarif -> new TarifEnVigueur(
                                acte.code(),
                                acte.libelle(),
                                acte.porteSurDent(),
                                acte.invasif(),
                                tarif.montant(),
                                tarif.baseRemboursement())));
    }
}
