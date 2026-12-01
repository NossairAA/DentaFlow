package fr.dentaflow.patients.domaine;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.Identifiants;
import jakarta.persistence.Embedded;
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

/** Antécédent médical, chirurgical ou traitement en cours. Jamais supprimé : il se retire. */
@Entity
@Table(name = "antecedent")
public class Antecedent {

    static final int LONGUEUR_MAXIMALE_DESCRIPTION = 500;

    @Id
    private UUID id;

    private UUID patientId;

    @Enumerated(EnumType.STRING)
    private TypeAntecedent type;

    private String description;

    private LocalDate dateSurvenue;

    private UUID saisiPar;

    private String saisiParNom;

    private Instant saisiLe;

    @Embedded
    private Retrait retrait;

    @Version
    private long version;

    protected Antecedent() {
        // Pour JPA.
    }

    /**
     * Saisit un antécédent. La date est facultative, mais jamais dans le futur.
     *
     * @param patient dossier modifiable, contrôlé par l'appelant
     */
    public static Antecedent saisir(
            Patient patient,
            TypeAntecedent type,
            String description,
            LocalDate dateSurvenue,
            Auteur auteur,
            LocalDate aujourdhui,
            Instant maintenant) {
        patient.verifierModifiable();
        Antecedent antecedent = new Antecedent();
        antecedent.id = Identifiants.nouveau();
        antecedent.patientId = patient.id();
        antecedent.type = Objects.requireNonNull(type, "Le type est obligatoire");
        antecedent.description = Validation.texte(
                description, LONGUEUR_MAXIMALE_DESCRIPTION, "PATIENTS_DESCRIPTION_INVALIDE", "La description");
        antecedent.dateSurvenue = dateSurvenue == null
                ? null
                : Validation.datePassee(dateSurvenue, aujourdhui, "PATIENTS_DATE_INVALIDE", "La date de l'antécédent");
        antecedent.saisiPar = auteur.id();
        antecedent.saisiParNom = auteur.nom();
        antecedent.saisiLe = maintenant;
        return antecedent;
    }

    /**
     * Retire l'antécédent, qui reste lisible dans le dossier avec son motif.
     *
     * @throws ConflitMetierException s'il est déjà retiré
     */
    public void retirer(Auteur auteur, String motif, Instant maintenant) {
        if (retire()) {
            throw new ConflitMetierException("PATIENTS_ENTREE_DEJA_RETIREE", "Cet antécédent est déjà retiré.");
        }
        this.retrait = Retrait.par(auteur, motif, maintenant);
    }

    public boolean retire() {
        return retrait != null;
    }

    public UUID id() {
        return id;
    }

    public UUID patientId() {
        return patientId;
    }

    public TypeAntecedent type() {
        return type;
    }

    public String description() {
        return description;
    }

    public LocalDate dateSurvenue() {
        return dateSurvenue;
    }

    public String saisiParNom() {
        return saisiParNom;
    }

    public Instant saisiLe() {
        return saisiLe;
    }

    public Retrait retrait() {
        return retrait;
    }
}
