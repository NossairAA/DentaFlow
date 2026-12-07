package fr.dentaflow.agenda.application;

import fr.dentaflow.agenda.SeanceDeSoin;
import fr.dentaflow.agenda.SeancesDeSoin;
import fr.dentaflow.agenda.domaine.Praticien;
import fr.dentaflow.agenda.domaine.PraticienRepository;
import fr.dentaflow.agenda.domaine.RendezVous;
import fr.dentaflow.agenda.domaine.RendezVousRepository;
import fr.dentaflow.agenda.domaine.StatutRendezVous;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.RendezVousId;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Implémentation de l'API publique des séances de soin, pour le schéma dentaire et la facturation. */
@Service
class ServiceSeancesDeSoin implements SeancesDeSoin {

    private final RendezVousRepository rendezVous;
    private final PraticienRepository praticiens;

    ServiceSeancesDeSoin(RendezVousRepository rendezVous, PraticienRepository praticiens) {
        this.rendezVous = rendezVous;
        this.praticiens = praticiens;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SeanceDeSoin> enCoursPour(PatientId patientId) {
        return rendezVous
                .findFirstByPatientIdAndStatutOrderByDebutDesc(patientId.valeur(), StatutRendezVous.EN_COURS)
                .map(this::seance);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SeanceDeSoin> lire(RendezVousId rendezVousId) {
        return rendezVous.findById(rendezVousId.valeur()).map(this::seance);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<SeanceDeSoin> verrouiller(RendezVousId rendezVousId) {
        return rendezVous.verrouillerEnLecture(rendezVousId.valeur()).map(this::seance);
    }

    private SeanceDeSoin seance(RendezVous rdv) {
        Praticien praticien = praticiens
                .findById(rdv.praticienId().valeur())
                .orElseThrow(() -> new IllegalStateException("Praticien absent pour le rendez-vous " + rdv.id()));
        return new SeanceDeSoin(
                rdv.rendezVousId(),
                rdv.patientId(),
                rdv.praticienId(),
                praticien.utilisateurId(),
                praticien.nom(),
                rdv.debut(),
                rdv.statut() == StatutRendezVous.EN_COURS,
                rdv.statut() == StatutRendezVous.TERMINE ? rdv.termineLe() : null);
    }
}
