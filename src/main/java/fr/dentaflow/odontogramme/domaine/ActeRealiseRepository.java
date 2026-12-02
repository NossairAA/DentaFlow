package fr.dentaflow.odontogramme.domaine;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Accès aux actes réalisés, en ajout seul : ni modification, ni suppression. */
public interface ActeRealiseRepository extends Repository<ActeRealise, UUID> {

    /** Écrit immédiatement, pour que la base contrôle l'unicité de l'annulation dans la transaction. */
    ActeRealise saveAndFlush(ActeRealise acte);

    Optional<ActeRealise> findByIdAndPatientId(UUID id, UUID patientId);

    boolean existsByActeAnnuleId(UUID acteAnnuleId);

    /** Actes et annulations du patient, du plus récent au plus ancien. */
    List<ActeRealise> findByPatientIdOrderByEnregistreLeDescIdDesc(UUID patientId);

    /** Actes et annulations d'un rendez-vous, dans l'ordre d'enregistrement. */
    List<ActeRealise> findByRendezVousIdOrderByEnregistreLeAscIdAsc(UUID rendezVousId);
}
