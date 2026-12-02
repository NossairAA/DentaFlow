package fr.dentaflow.catalogue.domaine;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

/** Accès aux actes du catalogue. Aucune suppression : un acte se désactive. */
public interface ActeCatalogueRepository extends Repository<ActeCatalogue, UUID> {

    ActeCatalogue save(ActeCatalogue acte);

    ActeCatalogue saveAndFlush(ActeCatalogue acte);

    @EntityGraph(attributePaths = "tarifs")
    Optional<ActeCatalogue> findById(UUID id);

    @EntityGraph(attributePaths = "tarifs")
    Optional<ActeCatalogue> findByCode(String code);

    boolean existsByCode(String code);

    /** Tout le catalogue avec ses tarifs, en une requête. Il compte quelques dizaines d'actes. */
    @EntityGraph(attributePaths = "tarifs")
    List<ActeCatalogue> findAllByOrderByCodeAsc();

    long count();
}
