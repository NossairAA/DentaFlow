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
import java.util.Objects;
import java.util.UUID;

/**
 * Allergie d'un patient. Une même substance ne figure qu'une fois parmi les allergies actives,
 * garanti par un index unique partiel. Jamais supprimée : elle se retire.
 */
@Entity
@Table(name = "allergie")
public class Allergie {

    static final int LONGUEUR_MAXIMALE_SUBSTANCE = 100;

    @Id
    private UUID id;

    private UUID patientId;

    private String substance;

    private String substanceNormalisee;

    @Enumerated(EnumType.STRING)
    private Severite severite;

    private UUID saisiPar;

    private String saisiParNom;

    private Instant saisiLe;

    @Embedded
    private Retrait retrait;

    @Version
    private long version;

    protected Allergie() {
        // Pour JPA.
    }

    /**
     * Saisit une allergie. L'appelant vérifie qu'elle n'est pas déjà active pour ce patient.
     *
     * @param patient dossier modifiable
     */
    public static Allergie saisir(
            Patient patient, String substance, Severite severite, Auteur auteur, Instant maintenant) {
        patient.verifierModifiable();
        Allergie allergie = new Allergie();
        allergie.id = Identifiants.nouveau();
        allergie.patientId = patient.id();
        allergie.substance =
                Validation.texte(substance, LONGUEUR_MAXIMALE_SUBSTANCE, "PATIENTS_SUBSTANCE_INVALIDE", "La substance");
        allergie.substanceNormalisee = Normalisation.normaliser(allergie.substance);
        allergie.severite = Objects.requireNonNull(severite, "La sévérité est obligatoire");
        allergie.saisiPar = auteur.id();
        allergie.saisiParNom = auteur.nom();
        allergie.saisiLe = maintenant;
        return allergie;
    }

    /**
     * Retire l'allergie, qui reste lisible dans le dossier avec son motif.
     *
     * @throws ConflitMetierException si elle est déjà retirée
     */
    public void retirer(Auteur auteur, String motif, Instant maintenant) {
        if (retire()) {
            throw new ConflitMetierException("PATIENTS_ENTREE_DEJA_RETIREE", "Cette allergie est déjà retirée.");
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

    public String substance() {
        return substance;
    }

    public String substanceNormalisee() {
        return substanceNormalisee;
    }

    public Severite severite() {
        return severite;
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
