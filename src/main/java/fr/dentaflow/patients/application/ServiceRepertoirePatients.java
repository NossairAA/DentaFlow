package fr.dentaflow.patients.application;

import fr.dentaflow.commun.PatientId;
import fr.dentaflow.patients.RepertoirePatients;
import fr.dentaflow.patients.ResumePatient;
import fr.dentaflow.patients.domaine.Patient;
import fr.dentaflow.patients.domaine.PatientRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implémentation de l'API publique du module, pour les autres modules. */
@Service
@Transactional(readOnly = true)
class ServiceRepertoirePatients implements RepertoirePatients {

    private final PatientRepository patients;

    ServiceRepertoirePatients(PatientRepository patients) {
        this.patients = patients;
    }

    @Override
    public Optional<ResumePatient> resume(PatientId id) {
        return patients.findById(id.valeur()).map(Patient::resume);
    }

    @Override
    public void verifierActif(PatientId id) {
        ServicePatients.trouver(patients, id.valeur()).verifierModifiable();
    }
}
