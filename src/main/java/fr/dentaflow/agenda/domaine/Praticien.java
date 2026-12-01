package fr.dentaflow.agenda.domaine;

import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RegleMetierException;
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
 * Praticien du cabinet, rattaché à un compte dentiste (ADR-0017). Son nom est figé à la création.
 *
 * <p>Un praticien ne se supprime pas, il se désactive. Un praticien inactif ne reçoit plus de
 * rendez-vous.
 */
@Entity
@Table(name = "praticien")
public class Praticien {

    static final int LONGUEUR_MAXIMALE_NOM = 100;

    @Id
    private UUID id;

    private UUID utilisateurId;

    private String nom;

    @Enumerated(EnumType.STRING)
    private Specialite specialite;

    private boolean actif;

    private Instant creeLe;

    private Instant modifieLe;

    @Version
    private long version;

    protected Praticien() {
        // Pour JPA.
    }

    private Praticien(UUID utilisateurId, String nom, Specialite specialite, Instant maintenant) {
        this.id = Identifiants.nouveau();
        this.utilisateurId = Objects.requireNonNull(utilisateurId, "Le compte est obligatoire");
        this.nom = Objects.requireNonNull(nom, "Le nom est obligatoire").strip();
        if (this.nom.isEmpty() || this.nom.length() > LONGUEUR_MAXIMALE_NOM) {
            throw new IllegalArgumentException("Nom de praticien invalide");
        }
        this.specialite = specialiteValide(specialite);
        this.actif = true;
        this.creeLe = maintenant;
        this.modifieLe = maintenant;
    }

    /** Crée un praticien actif, pour un compte dont le rôle a déjà été vérifié. */
    public static Praticien creer(UUID utilisateurId, String nom, Specialite specialite, Instant maintenant) {
        return new Praticien(utilisateurId, nom, specialite, maintenant);
    }

    /**
     * Change la spécialité et l'activité.
     *
     * @param versionLue version lue par l'administrateur avant sa saisie
     */
    public void modifier(Specialite nouvelleSpecialite, boolean nouvelActif, long versionLue, Instant maintenant) {
        Versions.verifier(versionLue, version);
        this.specialite = specialiteValide(nouvelleSpecialite);
        this.actif = nouvelActif;
        this.modifieLe = maintenant;
    }

    private static Specialite specialiteValide(Specialite specialite) {
        if (specialite == null) {
            throw new RegleMetierException("AGENDA_SPECIALITE_INVALIDE", "La spécialité est obligatoire.");
        }
        return specialite;
    }

    public PraticienId praticienId() {
        return new PraticienId(id);
    }

    public UUID id() {
        return id;
    }

    public UUID utilisateurId() {
        return utilisateurId;
    }

    public String nom() {
        return nom;
    }

    public Specialite specialite() {
        return specialite;
    }

    public boolean actif() {
        return actif;
    }

    public long version() {
        return version;
    }
}
