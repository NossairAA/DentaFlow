package fr.dentaflow.patients.domaine;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Accès aux antécédents. Aucune suppression : un antécédent se retire. */
public interface AntecedentRepository extends Repository<Antecedent, UUID> {

    Antecedent save(Antecedent antecedent);

    Optional<Antecedent> findByIdAndPatientId(UUID id, UUID patientId);

    List<Antecedent> findByPatientIdOrderBySaisiLeDescIdDesc(UUID patientId);
}
