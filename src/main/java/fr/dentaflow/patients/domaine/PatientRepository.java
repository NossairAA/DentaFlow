package fr.dentaflow.patients.domaine;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Accès aux dossiers. Aucune suppression : un dossier s'archive. */
public interface PatientRepository extends Repository<Patient, UUID> {

    Patient save(Patient patient);

    Optional<Patient> findById(UUID id);

    long count();

    List<Patient> findByIdIn(Collection<UUID> ids);

    /**
     * Dossiers dont le nom ou le prénom normalisé commence par le préfixe, triés par nom et prénom.
     *
     * @param prefixe forme normalisée suivie de {@code %}, sans autre joker
     */
    @Query("select p from Patient p where p.statut in :statuts"
            + " and (p.nomNormalise like :prefixe or p.prenomNormalise like :prefixe)"
            + " order by p.nomNormalise, p.prenomNormalise, p.id")
    Page<Patient> rechercher(String prefixe, Collection<StatutPatient> statuts, Pageable page);
}
