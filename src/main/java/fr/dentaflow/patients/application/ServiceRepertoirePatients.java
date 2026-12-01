package fr.dentaflow.patients.application;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.patients.RepertoirePatients;
import fr.dentaflow.patients.ResumePatient;
import fr.dentaflow.patients.domaine.Patient;
import fr.dentaflow.patients.domaine.PatientRepository;
import fr.dentaflow.patients.domaine.StatutPatient;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implémentation de l'API publique du module, pour les autres modules. */
@Service
@Transactional(readOnly = true)
class ServiceRepertoirePatients implements RepertoirePatients {

    static final int MAXIMUM = 200;

    private final PatientRepository patients;

    ServiceRepertoirePatients(PatientRepository patients) {
        this.patients = patients;
    }

    @Override
    public Optional<ResumePatient> resume(PatientId id) {
        return patients.findById(id.valeur()).map(Patient::resume);
    }

    @Override
    public Map<PatientId, ResumePatient> resumes(Collection<PatientId> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return patients
                .findByIdIn(ids.stream().map(PatientId::valeur).distinct().toList())
                .stream()
                .map(Patient::resume)
                .collect(Collectors.toUnmodifiableMap(ResumePatient::id, Function.identity()));
    }

    @Override
    public List<ResumePatient> premiersActifs(int nombre) {
        if (nombre < 1 || nombre > MAXIMUM) {
            throw new IllegalArgumentException("Nombre de dossiers invalide : " + nombre);
        }
        return patients.rechercher("%", EnumSet.of(StatutPatient.ACTIF), PageRequest.of(0, nombre))
                .map(Patient::resume)
                .getContent();
    }

    @Override
    public void verifierActif(PatientId id) {
        ServicePatients.trouver(patients, id.valeur()).verifierModifiable();
    }
}
