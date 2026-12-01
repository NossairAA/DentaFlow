package fr.dentaflow.agenda.domaine;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Accès aux fauteuils. Aucune suppression : un fauteuil se désactive. */
public interface FauteuilRepository extends Repository<Fauteuil, UUID> {

    Fauteuil save(Fauteuil fauteuil);

    Optional<Fauteuil> findById(UUID id);

    boolean existsByLibelleNormalise(String libelleNormalise);

    boolean existsByLibelleNormaliseAndIdNot(String libelleNormalise, UUID id);

    List<Fauteuil> findAllByOrderByLibelleAsc();

    long count();
}
