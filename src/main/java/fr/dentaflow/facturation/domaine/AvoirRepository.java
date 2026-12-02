package fr.dentaflow.facturation.domaine;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvoirRepository extends JpaRepository<Avoir, UUID> {

    List<Avoir> findByFactureIdOrderByEmisLeAscIdAsc(UUID factureId);

    List<Avoir> findByFactureIdIn(Collection<UUID> factureIds);
}
