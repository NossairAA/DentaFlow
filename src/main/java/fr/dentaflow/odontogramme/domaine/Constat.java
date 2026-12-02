package fr.dentaflow.odontogramme.domaine;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.Identifiants;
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
 * Constat de l'état d'une dent. Saisi par un assistant, il attend la validation d'un dentiste. Saisi
 * par un dentiste, il est validé d'office. Seul un constat validé fixe l'état de la dent. Un constat
 * traité ne change plus : un nouvel état passe par un nouveau constat.
 */
@Entity
@Table(name = "constat_dent")
public class Constat {

    @Id
    private UUID id;

    private UUID patientId;

    private int numeroDent;

    @Enumerated(EnumType.STRING)
    private EtatDentaire etat;

    private String commentaire;

    @Enumerated(EnumType.STRING)
    private StatutConstat statut;

    private UUID auteurId;

    private String auteurNom;

    private Instant saisiLe;

    private UUID traiteParId;

    private String traiteParNom;

    private Instant traiteLe;

    private String motifRejet;

    @Version
    private long version;

    protected Constat() {
        // Pour JPA.
    }

    private Constat(
            UUID patientId, NumeroDent dent, EtatDentaire etat, String commentaire, Auteur auteur, Instant maintenant) {
        this.id = Identifiants.nouveau();
        this.patientId = Objects.requireNonNull(patientId, "Le patient est obligatoire");
        this.numeroDent =
                Objects.requireNonNull(dent, "La dent est obligatoire").valeur();
        this.etat = Objects.requireNonNull(etat, "L'état est obligatoire");
        this.commentaire = Textes.commentaire(commentaire);
        this.statut = StatutConstat.A_VALIDER;
        this.auteurId = auteur.id();
        this.auteurNom = auteur.nom();
        this.saisiLe = maintenant;
    }

    /**
     * Saisit un constat.
     *
     * @param valideDOffice vrai si l'auteur est dentiste : le constat fixe aussitôt l'état de la dent
     */
    public static Constat saisir(
            UUID patientId,
            NumeroDent dent,
            EtatDentaire etat,
            String commentaire,
            Auteur auteur,
            boolean valideDOffice,
            Instant maintenant) {
        Constat constat = new Constat(patientId, dent, etat, commentaire, auteur, maintenant);
        if (valideDOffice) {
            constat.valider(auteur, maintenant);
        }
        return constat;
    }

    /** A_VALIDER vers VALIDE, par un dentiste. */
    public void valider(Auteur dentiste, Instant maintenant) {
        traiter(StatutConstat.VALIDE, dentiste, maintenant);
    }

    /** A_VALIDER vers REJETE, par un dentiste, avec un motif. */
    public void rejeter(Auteur dentiste, String motif, Instant maintenant) {
        String motifVerifie = Textes.motif(motif);
        traiter(StatutConstat.REJETE, dentiste, maintenant);
        this.motifRejet = motifVerifie;
    }

    private void traiter(StatutConstat nouveau, Auteur dentiste, Instant maintenant) {
        if (statut != StatutConstat.A_VALIDER) {
            throw new ConflitMetierException(
                    "ODONTOGRAMME_CONSTAT_DEJA_TRAITE", "Ce constat a déjà été validé ou rejeté.");
        }
        this.statut = nouveau;
        this.traiteParId = dentiste.id();
        this.traiteParNom = dentiste.nom();
        this.traiteLe = maintenant;
    }

    public UUID id() {
        return id;
    }

    public UUID patientId() {
        return patientId;
    }

    public NumeroDent dent() {
        return new NumeroDent(numeroDent);
    }

    public EtatDentaire etat() {
        return etat;
    }

    public String commentaire() {
        return commentaire;
    }

    public StatutConstat statut() {
        return statut;
    }

    public UUID auteurId() {
        return auteurId;
    }

    public String auteurNom() {
        return auteurNom;
    }

    public Instant saisiLe() {
        return saisiLe;
    }

    public String traiteParNom() {
        return traiteParNom;
    }

    public Instant traiteLe() {
        return traiteLe;
    }

    public String motifRejet() {
        return motifRejet;
    }
}
