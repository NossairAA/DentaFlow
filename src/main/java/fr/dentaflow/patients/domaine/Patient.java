package fr.dentaflow.patients.domaine;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.patients.ResumePatient;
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
 * Identité et coordonnées d'un patient. Données fictives uniquement.
 *
 * <p>Un dossier n'est jamais supprimé. Il s'archive et passe alors en lecture seule, définitivement.
 * Une modification porte la version lue par l'utilisateur : une version périmée est refusée, pour ne
 * pas écraser la saisie d'un collègue.
 */
@Entity
@Table(name = "patient")
public class Patient {

    static final int LONGUEUR_MAXIMALE_NOM = 100;
    static final int LONGUEUR_MAXIMALE_TELEPHONE = 20;
    static final int LONGUEUR_MAXIMALE_COURRIEL = 254;
    static final int LONGUEUR_MAXIMALE_ADRESSE = 300;

    @Id
    private UUID id;

    private String nom;

    private String prenom;

    private String nomNormalise;

    private String prenomNormalise;

    private LocalDate dateNaissance;

    private String telephone;

    private String courriel;

    private String adresse;

    @Enumerated(EnumType.STRING)
    private StatutPatient statut;

    private Instant archiveLe;

    private UUID archivePar;

    private LocalDate dateDernierPassage;

    private Instant creeLe;

    private Instant modifieLe;

    @Version
    private long version;

    protected Patient() {
        // Pour JPA.
    }

    private Patient(DonneesPatient donnees, LocalDate aujourdhui, Instant maintenant) {
        this.id = Identifiants.nouveau();
        this.statut = StatutPatient.ACTIF;
        this.creeLe = maintenant;
        appliquer(donnees, aujourdhui, maintenant);
    }

    /** Crée un dossier actif. */
    public static Patient creer(DonneesPatient donnees, LocalDate aujourdhui, Instant maintenant) {
        return new Patient(Objects.requireNonNull(donnees, "Les données sont obligatoires"), aujourdhui, maintenant);
    }

    /**
     * Remplace l'identité et les coordonnées.
     *
     * @param versionLue version du dossier lue par l'utilisateur avant sa saisie
     * @throws ConflitMetierException si le dossier est archivé ou a été modifié entre-temps
     */
    public void modifier(DonneesPatient donnees, long versionLue, LocalDate aujourdhui, Instant maintenant) {
        verifierModifiable();
        if (versionLue != version) {
            throw new ConflitMetierException(
                    "MODIFICATION_CONCURRENTE", "La donnée a été modifiée entre-temps. Rechargez-la puis réessayez.");
        }
        appliquer(Objects.requireNonNull(donnees, "Les données sont obligatoires"), aujourdhui, maintenant);
    }

    /** Archive le dossier, qui passe définitivement en lecture seule. */
    public void archiver(UUID auteur, Instant maintenant) {
        verifierModifiable();
        this.statut = StatutPatient.ARCHIVE;
        this.archiveLe = maintenant;
        this.archivePar = Objects.requireNonNull(auteur, "L'auteur de l'archivage est obligatoire");
        this.modifieLe = maintenant;
    }

    /**
     * Refuse toute écriture sur un dossier archivé, y compris l'ajout d'une donnée médicale.
     *
     * @throws ConflitMetierException si le dossier est archivé
     */
    public void verifierModifiable() {
        if (archive()) {
            throw new ConflitMetierException(
                    "PATIENTS_DOSSIER_ARCHIVE", "Ce dossier est archivé. Il est en lecture seule.");
        }
    }

    private void appliquer(DonneesPatient donnees, LocalDate aujourdhui, Instant maintenant) {
        this.nom = Validation.texte(donnees.nom(), LONGUEUR_MAXIMALE_NOM, "PATIENTS_NOM_INVALIDE", "Le nom");
        this.prenom =
                Validation.texte(donnees.prenom(), LONGUEUR_MAXIMALE_NOM, "PATIENTS_PRENOM_INVALIDE", "Le prénom");
        this.nomNormalise = Normalisation.normaliser(nom);
        this.prenomNormalise = Normalisation.normaliser(prenom);
        this.dateNaissance = Validation.datePassee(
                donnees.dateNaissance(), aujourdhui, "PATIENTS_DATE_NAISSANCE_INVALIDE", "La date de naissance");
        this.telephone = Validation.texteFacultatif(
                donnees.telephone(), LONGUEUR_MAXIMALE_TELEPHONE, "PATIENTS_TELEPHONE_INVALIDE", "Le téléphone");
        this.courriel = Validation.texteFacultatif(
                donnees.courriel(), LONGUEUR_MAXIMALE_COURRIEL, "PATIENTS_COURRIEL_INVALIDE", "Le courriel");
        this.adresse = Validation.texteFacultatif(
                donnees.adresse(), LONGUEUR_MAXIMALE_ADRESSE, "PATIENTS_ADRESSE_INVALIDE", "L'adresse");
        this.modifieLe = maintenant;
    }

    public ResumePatient resume() {
        return new ResumePatient(patientId(), nom, prenom, dateNaissance, archive());
    }

    public boolean archive() {
        return statut == StatutPatient.ARCHIVE;
    }

    public PatientId patientId() {
        return new PatientId(id);
    }

    public UUID id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public String prenom() {
        return prenom;
    }

    public LocalDate dateNaissance() {
        return dateNaissance;
    }

    public String telephone() {
        return telephone;
    }

    public String courriel() {
        return courriel;
    }

    public String adresse() {
        return adresse;
    }

    public StatutPatient statut() {
        return statut;
    }

    public Instant archiveLe() {
        return archiveLe;
    }

    public long version() {
        return version;
    }
}
