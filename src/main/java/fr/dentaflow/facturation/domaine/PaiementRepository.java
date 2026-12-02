package fr.dentaflow.facturation.domaine;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaiementRepository extends JpaRepository<Paiement, UUID> {

    Optional<Paiement> findByCleIdempotence(String cle);

    List<Paiement> findByFactureIdOrderByRecuLeAscIdAsc(UUID factureId);

    List<Paiement> findByFactureIdIn(Collection<UUID> factureIds);
}
