package fr.dentaflow.patients.infrastructure;

import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.JournalAudit;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.patients.domaine.Allergie;
import fr.dentaflow.patients.domaine.AllergieRepository;
import fr.dentaflow.patients.domaine.Antecedent;
import fr.dentaflow.patients.domaine.AntecedentRepository;
import fr.dentaflow.patients.domaine.Auteur;
import fr.dentaflow.patients.domaine.Consentement;
import fr.dentaflow.patients.domaine.ConsentementRepository;
import fr.dentaflow.patients.domaine.Patient;
import fr.dentaflow.patients.domaine.PatientRepository;
import fr.dentaflow.patients.infrastructure.GenerateurPatientsDemonstration.PatientGenere;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crée un jeu de patients fictifs réaliste pour la démonstration, si aucun patient n'existe encore.
 *
 * <p>Actif seulement si {@code dentaflow.demo.actif} vaut {@code true}. Le jeu vient de {@link
 * GenerateurPatientsDemonstration} : quatre-vingts patients reproductibles, avec un dossier médical
 * cohérent avec l'âge. La création est écrite dans le journal d'audit, sans acteur.
 */
@Component
@ConditionalOnBooleanProperty("dentaflow.demo.actif")
class PatientsDemonstration implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(PatientsDemonstration.class);

    private final PatientRepository patients;
    private final AntecedentRepository antecedents;
    private final AllergieRepository allergies;
    private final ConsentementRepository consentements;
    private final JournalAudit journal;
    private final Clock horloge;

    PatientsDemonstration(
            PatientRepository patients,
            AntecedentRepository antecedents,
            AllergieRepository allergies,
            ConsentementRepository consentements,
            JournalAudit journal,
            Clock horloge) {
        this.patients = patients;
        this.antecedents = antecedents;
        this.allergies = allergies;
        this.consentements = consentements;
        this.journal = journal;
        this.horloge = horloge;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        if (patients.count() > 0) {
            return;
        }
        Instant maintenant = horloge.instant();
        LocalDate aujourdhui = LocalDate.ofInstant(maintenant, Temps.FUSEAU_METIER);
        Auteur auteur = Auteur.demonstration();
        List<PatientGenere> jeu = GenerateurPatientsDemonstration.generer(aujourdhui);
        for (PatientGenere genere : jeu) {
            Patient patient = patients.save(Patient.creer(genere.donnees(), aujourdhui, maintenant));
            genere.allergies()
                    .forEach(allergie -> allergies.save(
                            Allergie.saisir(patient, allergie.substance(), allergie.severite(), auteur, maintenant)));
            genere.antecedents()
                    .forEach(antecedent -> antecedents.save(Antecedent.saisir(
                            patient,
                            antecedent.type(),
                            antecedent.description(),
                            antecedent.dateSurvenue(),
                            auteur,
                            aujourdhui,
                            maintenant)));
            genere.consentements()
                    .forEach(consentement -> consentements.save(Consentement.enregistrer(
                            patient,
                            consentement.objet(),
                            consentement.dateSignature(),
                            auteur,
                            aujourdhui,
                            maintenant)));
        }

        journal.enregistrerDansLaTransaction(EvenementAudit.succes("PATIENTS_DEMO_CREES"));
        LOG.info("Patients de démonstration créés : {}", jeu.size());
    }
}
