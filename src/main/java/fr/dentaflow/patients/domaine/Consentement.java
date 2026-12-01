package fr.dentaflow.patients.domaine;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.Identifiants;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Consentement signé par le patient. Il ne se modifie pas : il se révoque, et la révocation reste
 * visible dans le dossier.
 */
@Entity
@Table(name = "consentement")
public class Consentement {

    @Id
    private UUID id;

    private UUID patientId;

    @Enumerated(EnumType.STRING)
    private ObjetConsentement objet;

    private LocalDate dateSignature;

    private UUID recueilliPar;

    private String recueilliParNom;

    private Instant enregistreLe;

    private Instant revoqueLe;

    private UUID revoquePar;

    private String revoqueParNom;

    @Version
    private long version;

    protected Consentement() {
        // Pour JPA.
    }

    /**
     * Enregistre un consentement signé, à une date passée ou du jour.
     *
     * @param patient dossier modifiable
     */
    public static Consentement enregistrer(
            Patient patient,
            ObjetConsentement objet,
            LocalDate dateSignature,
            Auteur auteur,
            LocalDate aujourdhui,
            Instant maintenant) {
        patient.verifierModifiable();
        Consentement consentement = new Consentement();
        consentement.id = Identifiants.nouveau();
        consentement.patientId = patient.id();
        consentement.objet = Objects.requireNonNull(objet, "L'objet est obligatoire");
        consentement.dateSignature = Validation.datePassee(
                dateSignature, aujourdhui, "PATIENTS_DATE_SIGNATURE_INVALIDE", "La date de signature");
        consentement.recueilliPar = auteur.id();
        consentement.recueilliParNom = auteur.nom();
        consentement.enregistreLe = maintenant;
        return consentement;
    }

    /**
     * Révoque le consentement, à la demande du patient.
     *
     * @throws ConflitMetierException s'il est déjà révoqué
     */
    public void revoquer(Auteur auteur, Instant maintenant) {
        if (revoque()) {
            throw new ConflitMetierException("PATIENTS_ENTREE_DEJA_RETIREE", "Ce consentement est déjà révoqué.");
        }
        Auteur identifie = auteur.identifie();
        this.revoqueLe = maintenant;
        this.revoquePar = identifie.id();
        this.revoqueParNom = identifie.nom();
    }

    public boolean revoque() {
        return revoqueLe != null;
    }

    public UUID id() {
        return id;
    }

    public UUID patientId() {
        return patientId;
    }

    public ObjetConsentement objet() {
        return objet;
    }

    public LocalDate dateSignature() {
        return dateSignature;
    }

    public String recueilliParNom() {
        return recueilliParNom;
    }

    public Instant enregistreLe() {
        return enregistreLe;
    }

    public Instant revoqueLe() {
        return revoqueLe;
    }

    public String revoqueParNom() {
        return revoqueParNom;
    }
}
