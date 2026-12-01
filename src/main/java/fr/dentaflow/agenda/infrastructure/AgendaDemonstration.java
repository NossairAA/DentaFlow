package fr.dentaflow.agenda.infrastructure;

import fr.dentaflow.agenda.domaine.Auteur;
import fr.dentaflow.agenda.domaine.Creneau;
import fr.dentaflow.agenda.domaine.Fauteuil;
import fr.dentaflow.agenda.domaine.FauteuilRepository;
import fr.dentaflow.agenda.domaine.HorairesCabinet;
import fr.dentaflow.agenda.domaine.Praticien;
import fr.dentaflow.agenda.domaine.PraticienRepository;
import fr.dentaflow.agenda.domaine.RendezVous;
import fr.dentaflow.agenda.domaine.RendezVousRepository;
import fr.dentaflow.agenda.domaine.Reservation;
import fr.dentaflow.agenda.domaine.Specialite;
import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.identite.AnnuaireComptes;
import fr.dentaflow.identite.FicheCompte;
import fr.dentaflow.identite.Role;
import fr.dentaflow.patients.RepertoirePatients;
import fr.dentaflow.patients.ResumePatient;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crée l'agenda de démonstration si aucun rendez-vous n'existe encore : un praticien rattaché au
 * premier compte dentiste, trois fauteuils, et des rendez-vous fictifs sur deux semaines.
 *
 * <p>Actif seulement si {@code dentaflow.demo.actif} vaut {@code true}. Lancé une fois l'application
 * prête, donc après la création des comptes et des patients de démonstration.
 */
@Component
@ConditionalOnBooleanProperty("dentaflow.demo.actif")
class AgendaDemonstration {

    private static final Logger LOG = LoggerFactory.getLogger(AgendaDemonstration.class);
    static final List<String> FAUTEUILS = List.of("Fauteuil 1", "Fauteuil 2", "Fauteuil 3");
    static final int NOMBRE_PATIENTS = 80;

    private final PraticienRepository praticiens;
    private final FauteuilRepository depotFauteuils;
    private final RendezVousRepository rendezVous;
    private final AnnuaireComptes annuaire;
    private final RepertoirePatients repertoire;
    private final HorairesCabinet horaires;
    private final JournalAudit journal;
    private final Clock horloge;

    AgendaDemonstration(
            PraticienRepository praticiens,
            FauteuilRepository fauteuils,
            RendezVousRepository rendezVous,
            AnnuaireComptes annuaire,
            RepertoirePatients repertoire,
            HorairesCabinet horaires,
            JournalAudit journal,
            Clock horloge) {
        this.praticiens = praticiens;
        this.depotFauteuils = fauteuils;
        this.rendezVous = rendezVous;
        this.annuaire = annuaire;
        this.repertoire = repertoire;
        this.horaires = horaires;
        this.journal = journal;
        this.horloge = horloge;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void creer() {
        if (rendezVous.count() > 0) {
            return;
        }
        Instant maintenant = horloge.instant();
        Optional<Praticien> praticien = praticien(maintenant);
        if (praticien.isEmpty()) {
            LOG.info("Agenda de démonstration non créé : aucun compte dentiste actif.");
            return;
        }
        List<Fauteuil> salle = fauteuils(maintenant);
        List<ResumePatient> patients = repertoire.premiersActifs(NOMBRE_PATIENTS);
        if (patients.isEmpty()) {
            LOG.info("Agenda de démonstration non créé : aucun patient actif.");
            return;
        }
        LocalDate aujourdhui = LocalDate.ofInstant(maintenant, Temps.FUSEAU_METIER);
        List<GenerateurAgendaDemonstration.RendezVousGenere> jeu =
                GenerateurAgendaDemonstration.generer(aujourdhui, patients.size(), salle.size());
        int crees = 0;
        for (GenerateurAgendaDemonstration.RendezVousGenere genere : jeu) {
            Creneau creneau = Creneau.de(genere.debut(), genere.dureeMinutes());
            if (creneau.debut().isBefore(maintenant)) {
                continue;
            }
            horaires.verifier(creneau);
            rendezVous.saveAndFlush(RendezVous.planifier(
                    new Reservation(
                            patients.get(genere.indicePatient()).id(),
                            praticien.get().praticienId(),
                            salle.get(genere.indiceFauteuil()).id(),
                            creneau,
                            genere.motif()),
                    Auteur.demonstration(),
                    maintenant));
            crees++;
        }
        journal.enregistrerDansLaTransaction(EvenementAudit.succes("AGENDA_DEMO_CREE"));
        LOG.info("Rendez-vous de démonstration créés : {}", crees);
    }

    private Optional<Praticien> praticien(Instant maintenant) {
        List<Praticien> existants = praticiens.findAllByOrderByNomAsc();
        if (!existants.isEmpty()) {
            return existants.stream().filter(Praticien::actif).findFirst();
        }
        return annuaire.comptesActifs(Role.DENTISTE).stream()
                .findFirst()
                .map((FicheCompte compte) -> praticiens.save(
                        Praticien.creer(compte.id(), compte.nomAffiche(), Specialite.OMNIPRATIQUE, maintenant)));
    }

    private List<Fauteuil> fauteuils(Instant maintenant) {
        List<Fauteuil> existants = depotFauteuils.findAllByOrderByLibelleAsc().stream()
                .filter(Fauteuil::actif)
                .toList();
        if (!existants.isEmpty()) {
            return existants;
        }
        return FAUTEUILS.stream()
                .map(libelle -> depotFauteuils.save(Fauteuil.creer(libelle, maintenant)))
                .toList();
    }
}
