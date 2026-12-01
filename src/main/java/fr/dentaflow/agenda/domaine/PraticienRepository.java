package fr.dentaflow.agenda.domaine;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Accès aux praticiens. Aucune suppression : un praticien se désactive. */
public interface PraticienRepository extends Repository<Praticien, UUID> {

    Praticien save(Praticien praticien);

    Optional<Praticien> findById(UUID id);

    Optional<Praticien> findByUtilisateurId(UUID utilisateurId);

    boolean existsByUtilisateurId(UUID utilisateurId);

    List<Praticien> findAllByOrderByNomAsc();

    long count();
}
