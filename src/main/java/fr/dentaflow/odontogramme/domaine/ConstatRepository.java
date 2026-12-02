package fr.dentaflow.odontogramme.domaine;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Accès aux constats. Aucune suppression : un constat se rejette. */
public interface ConstatRepository extends Repository<Constat, UUID> {

    Constat save(Constat constat);

    long count();

    Optional<Constat> findByIdAndPatientId(UUID id, UUID patientId);

    /** Constats du patient, du plus récent au plus ancien. */
    List<Constat> findByPatientIdOrderBySaisiLeDescIdDesc(UUID patientId);
}
