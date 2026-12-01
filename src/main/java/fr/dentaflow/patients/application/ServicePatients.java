package fr.dentaflow.patients.application;

import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.patients.domaine.DonneesPatient;
import fr.dentaflow.patients.domaine.Normalisation;
import fr.dentaflow.patients.domaine.Patient;
import fr.dentaflow.patients.domaine.PatientRepository;
import fr.dentaflow.patients.domaine.StatutPatient;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Identité, coordonnées et archivage des patients. Le contrôle du rôle est fait à l'entrée de l'API,
 * le contrôle du dossier archivé ici, par le domaine.
 */
@Service
@Transactional
public class ServicePatients {

    public static final int LONGUEUR_MINIMALE_RECHERCHE = 2;

    private final PatientRepository patients;
    private final AuditPatients audit;
    private final Clock horloge;

    ServicePatients(PatientRepository patients, AuditPatients audit, Clock horloge) {
        this.patients = patients;
        this.audit = audit;
        this.horloge = horloge;
    }

    /**
     * Recherche par préfixe du nom ou du prénom, sans tenir compte des accents ni des majuscules.
     * Sans critère, tous les dossiers sont listés par ordre alphabétique.
     *
     * @throws RegleMetierException si le critère compte moins de {@value #LONGUEUR_MINIMALE_RECHERCHE}
     *     caractères utiles
     */
    @Transactional(readOnly = true)
    public Page<Patient> rechercher(
            String critere, boolean inclureArchives, int page, int taille, UtilisateurConnecte auteur) {
        String forme = Normalisation.normaliser(critere);
        boolean critereSaisi = critere != null && !critere.isBlank();
        if (critereSaisi && forme.length() < LONGUEUR_MINIMALE_RECHERCHE) {
            throw new RegleMetierException(
                    "PATIENTS_RECHERCHE_TROP_COURTE",
                    "Saisissez au moins " + LONGUEUR_MINIMALE_RECHERCHE + " lettres pour rechercher.");
        }
        Set<StatutPatient> statuts =
                inclureArchives ? EnumSet.allOf(StatutPatient.class) : EnumSet.of(StatutPatient.ACTIF);
        Page<Patient> resultat = patients.rechercher(forme + "%", statuts, PageRequest.of(page, taille));
        audit.recherche(auteur);
        return resultat;
    }

    public Patient creer(DonneesPatient donnees, UtilisateurConnecte auteur) {
        Patient patient = patients.save(Patient.creer(donnees, aujourdhui(), horloge.instant()));
        audit.modification("PATIENT_CREE", auteur, AuditPatients.RESSOURCE_PATIENT, patient.id(), patient.id());
        return patient;
    }

    @Transactional(readOnly = true)
    public Patient consulter(UUID id, UtilisateurConnecte auteur) {
        Patient patient = trouver(patients, id);
        audit.lecture("PATIENT_CONSULTE", auteur, id);
        return patient;
    }

    /** Remplace l'identité et les coordonnées, si la version lue est toujours la version courante. */
    public Patient modifier(UUID id, DonneesPatient donnees, long versionLue, UtilisateurConnecte auteur) {
        Patient patient = trouver(patients, id);
        patient.modifier(donnees, versionLue, aujourdhui(), horloge.instant());
        audit.modification("PATIENT_MODIFIE", auteur, AuditPatients.RESSOURCE_PATIENT, id, id);
        return patient;
    }

    /** Archive le dossier, qui passe définitivement en lecture seule. */
    public Patient archiver(UUID id, UtilisateurConnecte auteur) {
        Patient patient = trouver(patients, id);
        patient.archiver(auteur.id(), horloge.instant());
        audit.modification("PATIENT_ARCHIVE", auteur, AuditPatients.RESSOURCE_PATIENT, id, id);
        return patient;
    }

    private LocalDate aujourdhui() {
        return LocalDate.ofInstant(horloge.instant(), Temps.FUSEAU_METIER);
    }

    static Patient trouver(PatientRepository patients, UUID id) {
        return patients.findById(id)
                .orElseThrow(
                        () -> new RessourceIntrouvableException("PATIENTS_INTROUVABLE", "Ce patient n'existe pas."));
    }
}
