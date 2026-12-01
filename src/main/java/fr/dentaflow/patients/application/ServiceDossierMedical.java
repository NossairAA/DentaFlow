package fr.dentaflow.patients.application;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import fr.dentaflow.commun.Temps;
import fr.dentaflow.identite.UtilisateurConnecte;
import fr.dentaflow.patients.domaine.Allergie;
import fr.dentaflow.patients.domaine.AllergieRepository;
import fr.dentaflow.patients.domaine.Antecedent;
import fr.dentaflow.patients.domaine.AntecedentRepository;
import fr.dentaflow.patients.domaine.Auteur;
import fr.dentaflow.patients.domaine.Consentement;
import fr.dentaflow.patients.domaine.ConsentementRepository;
import fr.dentaflow.patients.domaine.Normalisation;
import fr.dentaflow.patients.domaine.ObjetConsentement;
import fr.dentaflow.patients.domaine.Patient;
import fr.dentaflow.patients.domaine.PatientRepository;
import fr.dentaflow.patients.domaine.Severite;
import fr.dentaflow.patients.domaine.TypeAntecedent;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Antécédents, allergies et consentements. Aucune suppression : une entrée se retire avec un motif,
 * un consentement se révoque. Un dossier archivé refuse toute écriture.
 */
@Service
@Transactional
public class ServiceDossierMedical {

    static final String RESSOURCE_ANTECEDENT = "ANTECEDENT";
    static final String RESSOURCE_ALLERGIE = "ALLERGIE";
    static final String RESSOURCE_CONSENTEMENT = "CONSENTEMENT";

    private final PatientRepository patients;
    private final AntecedentRepository antecedents;
    private final AllergieRepository allergies;
    private final ConsentementRepository consentements;
    private final AuditPatients audit;
    private final Clock horloge;

    ServiceDossierMedical(
            PatientRepository patients,
            AntecedentRepository antecedents,
            AllergieRepository allergies,
            ConsentementRepository consentements,
            AuditPatients audit,
            Clock horloge) {
        this.patients = patients;
        this.antecedents = antecedents;
        this.allergies = allergies;
        this.consentements = consentements;
        this.audit = audit;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public DossierMedical consulter(UUID patientId, UtilisateurConnecte auteur) {
        ServicePatients.trouver(patients, patientId);
        DossierMedical dossier = new DossierMedical(
                antecedents.findByPatientIdOrderBySaisiLeDescIdDesc(patientId),
                allergies.findByPatientIdOrderBySaisiLeDescIdDesc(patientId),
                consentements.findByPatientIdOrderByDateSignatureDescIdDesc(patientId));
        audit.lecture("DOSSIER_MEDICAL_CONSULTE", auteur, patientId);
        return dossier;
    }

    public Antecedent ajouterAntecedent(
            UUID patientId, TypeAntecedent type, String description, LocalDate date, UtilisateurConnecte auteur) {
        Patient patient = ServicePatients.trouver(patients, patientId);
        Antecedent antecedent = antecedents.save(
                Antecedent.saisir(patient, type, description, date, auteur(auteur), aujourdhui(), horloge.instant()));
        audit.modification("ANTECEDENT_AJOUTE", auteur, RESSOURCE_ANTECEDENT, antecedent.id(), patientId);
        return antecedent;
    }

    public Antecedent retirerAntecedent(UUID patientId, UUID antecedentId, String motif, UtilisateurConnecte auteur) {
        ServicePatients.trouver(patients, patientId).verifierModifiable();
        Antecedent antecedent = antecedents
                .findByIdAndPatientId(antecedentId, patientId)
                .orElseThrow(() -> introuvable("Cet antécédent n'existe pas."));
        antecedent.retirer(auteur(auteur), motif, horloge.instant());
        audit.modification("ANTECEDENT_RETIRE", auteur, RESSOURCE_ANTECEDENT, antecedentId, patientId);
        return antecedent;
    }

    /**
     * Ajoute une allergie. Une substance déjà active pour ce patient est refusée. Un index unique
     * partiel le garantit aussi en base, en cas de saisies simultanées.
     */
    public Allergie ajouterAllergie(UUID patientId, String substance, Severite severite, UtilisateurConnecte auteur) {
        Patient patient = ServicePatients.trouver(patients, patientId);
        if (allergies.existeActive(patientId, Normalisation.normaliser(substance))) {
            throw new ConflitMetierException(
                    "PATIENTS_ALLERGIE_EN_DOUBLE", "Cette allergie figure déjà dans le dossier.");
        }
        Allergie allergie =
                allergies.save(Allergie.saisir(patient, substance, severite, auteur(auteur), horloge.instant()));
        audit.modification("ALLERGIE_AJOUTEE", auteur, RESSOURCE_ALLERGIE, allergie.id(), patientId);
        return allergie;
    }

    public Allergie retirerAllergie(UUID patientId, UUID allergieId, String motif, UtilisateurConnecte auteur) {
        ServicePatients.trouver(patients, patientId).verifierModifiable();
        Allergie allergie = allergies
                .findByIdAndPatientId(allergieId, patientId)
                .orElseThrow(() -> introuvable("Cette allergie n'existe pas."));
        allergie.retirer(auteur(auteur), motif, horloge.instant());
        audit.modification("ALLERGIE_RETIREE", auteur, RESSOURCE_ALLERGIE, allergieId, patientId);
        return allergie;
    }

    public Consentement enregistrerConsentement(
            UUID patientId, ObjetConsentement objet, LocalDate dateSignature, UtilisateurConnecte auteur) {
        Patient patient = ServicePatients.trouver(patients, patientId);
        Consentement consentement = consentements.save(Consentement.enregistrer(
                patient, objet, dateSignature, auteur(auteur), aujourdhui(), horloge.instant()));
        audit.modification("CONSENTEMENT_ENREGISTRE", auteur, RESSOURCE_CONSENTEMENT, consentement.id(), patientId);
        return consentement;
    }

    public Consentement revoquerConsentement(UUID patientId, UUID consentementId, UtilisateurConnecte auteur) {
        ServicePatients.trouver(patients, patientId).verifierModifiable();
        Consentement consentement = consentements
                .findByIdAndPatientId(consentementId, patientId)
                .orElseThrow(() -> introuvable("Ce consentement n'existe pas."));
        consentement.revoquer(auteur(auteur), horloge.instant());
        audit.modification("CONSENTEMENT_REVOQUE", auteur, RESSOURCE_CONSENTEMENT, consentementId, patientId);
        return consentement;
    }

    private static Auteur auteur(UtilisateurConnecte utilisateur) {
        return new Auteur(utilisateur.id(), utilisateur.nomAffiche());
    }

    private static RessourceIntrouvableException introuvable(String message) {
        return new RessourceIntrouvableException("PATIENTS_ENTREE_INTROUVABLE", message);
    }

    private LocalDate aujourdhui() {
        return LocalDate.ofInstant(horloge.instant(), Temps.FUSEAU_METIER);
    }
}
