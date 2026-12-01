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
import fr.dentaflow.patients.domaine.DonneesPatient;
import fr.dentaflow.patients.domaine.ObjetConsentement;
import fr.dentaflow.patients.domaine.Patient;
import fr.dentaflow.patients.domaine.PatientRepository;
import fr.dentaflow.patients.domaine.Severite;
import fr.dentaflow.patients.domaine.TypeAntecedent;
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
 * Crée des patients fictifs pour la démonstration, si aucun patient n'existe encore.
 *
 * <p>Actif seulement si {@code dentaflow.demo.actif} vaut {@code true}. Noms manifestement fictifs,
 * courriels en {@code example.test}, téléphones de la tranche réservée à la fiction. La création est
 * écrite dans le journal d'audit, sans acteur.
 */
@Component
@ConditionalOnBooleanProperty("dentaflow.demo.actif")
class PatientsDemonstration implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(PatientsDemonstration.class);

    static final List<DonneesPatient> PATIENTS = List.of(
            patient("Exemple", "Élodie", 1988, 3, 14, "01 99 00 10 01", "elodie.exemple@example.test"),
            patient("Fictif", "Jean", 1954, 11, 2, "01 99 00 10 02", null),
            patient("Démo", "Inès", 2012, 6, 25, null, "parents.demo@example.test"),
            patient("Essai", "Marc", 1971, 1, 9, "01 99 00 10 04", "marc.essai@example.test"),
            patient("Maquette", "Sophie", 1995, 9, 30, "01 99 00 10 05", null),
            patient("Modèle", "Karim", 1980, 4, 17, null, null),
            patient("Spécimen", "Louise", 1947, 12, 5, "01 99 00 10 07", null),
            patient("Prototype", "Noé", 2004, 8, 21, null, "noe.prototype@example.test"));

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
        List<Patient> crees = PATIENTS.stream()
                .map(donnees -> patients.save(Patient.creer(donnees, aujourdhui, maintenant)))
                .toList();

        Patient elodie = crees.get(0);
        allergies.save(Allergie.saisir(elodie, "Pénicilline", Severite.SEVERE, auteur, maintenant));
        antecedents.save(Antecedent.saisir(
                elodie, TypeAntecedent.MEDICAL, "Asthme léger, fictif", null, auteur, aujourdhui, maintenant));
        consentements.save(Consentement.enregistrer(
                elodie,
                ObjetConsentement.SOINS_CONSERVATEURS,
                aujourdhui.minusMonths(2),
                auteur,
                aujourdhui,
                maintenant));

        Patient jean = crees.get(1);
        antecedents.save(Antecedent.saisir(
                jean,
                TypeAntecedent.TRAITEMENT_EN_COURS,
                "Anticoagulant, traitement fictif",
                null,
                auteur,
                aujourdhui,
                maintenant));
        antecedents.save(Antecedent.saisir(
                jean,
                TypeAntecedent.CHIRURGICAL,
                "Pose d'une prothèse de hanche, fictive",
                LocalDate.of(2015, 5, 12),
                auteur,
                aujourdhui,
                maintenant));
        allergies.save(Allergie.saisir(jean, "Latex", Severite.MODEREE, auteur, maintenant));
        consentements.save(Consentement.enregistrer(
                jean, ObjetConsentement.CHIRURGIE, aujourdhui.minusWeeks(3), auteur, aujourdhui, maintenant));
        consentements.save(Consentement.enregistrer(
                jean, ObjetConsentement.ANESTHESIE, aujourdhui.minusWeeks(3), auteur, aujourdhui, maintenant));

        Patient ines = crees.get(2);
        consentements.save(Consentement.enregistrer(
                ines, ObjetConsentement.ORTHODONTIE, aujourdhui.minusMonths(6), auteur, aujourdhui, maintenant));

        journal.enregistrerDansLaTransaction(EvenementAudit.succes("PATIENTS_DEMO_CREES"));
        LOG.info("Patients de démonstration créés : {}", crees.size());
    }

    private static DonneesPatient patient(
            String nom, String prenom, int annee, int mois, int jour, String telephone, String courriel) {
        return new DonneesPatient(
                nom, prenom, LocalDate.of(annee, mois, jour), telephone, courriel, "1 rue de l'Exemple, 75000 Paris");
    }
}
