package fr.dentaflow.patients.domaine;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Accès aux allergies. Aucune suppression : une allergie se retire. */
public interface AllergieRepository extends Repository<Allergie, UUID> {

    Allergie save(Allergie allergie);

    Optional<Allergie> findByIdAndPatientId(UUID id, UUID patientId);

    List<Allergie> findByPatientIdOrderBySaisiLeDescIdDesc(UUID patientId);

    @Query("select count(a) > 0 from Allergie a where a.patientId = :patientId"
            + " and a.substanceNormalisee = :substanceNormalisee and a.retrait.retireLe is null")
    boolean existeActive(UUID patientId, String substanceNormalisee);
}
