package fr.dentaflow.patients.domaine;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Accès aux consentements. Aucune suppression : un consentement se révoque. */
public interface ConsentementRepository extends Repository<Consentement, UUID> {

    Consentement save(Consentement consentement);

    Optional<Consentement> findByIdAndPatientId(UUID id, UUID patientId);

    List<Consentement> findByPatientIdOrderByDateSignatureDescIdDesc(UUID patientId);
}
