package fr.dentaflow.agenda.domaine;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.PatientId;
import fr.dentaflow.commun.PraticienId;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RendezVousId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Rendez-vous d'un patient avec un praticien, sur un fauteuil.
 *
 * <p>Cycle de vie : PLANIFIE vers ARRIVE, ANNULE ou ABSENT, ARRIVE vers EN_COURS, EN_COURS vers
 * TERMINE. Toute autre transition est refusée. Un rendez-vous n'est jamais supprimé.
 *
 * <p>L'absence de chevauchement est garantie par les contraintes d'exclusion de PostgreSQL, pas par
 * ce code : seule la base tient face à deux réservations concurrentes. Chaque modification porte la
 * version lue par l'utilisateur.
 */
@Entity
@Table(name = "rendez_vous")
public class RendezVous {

    /** Un patient peut être accueilli jusqu'à deux heures avant l'heure de son rendez-vous. */
    public static final Duration AVANCE_ARRIVEE = Duration.ofHours(2);

    @Id
    private UUID id;

    private UUID patientId;

    private UUID praticienId;

    private UUID fauteuilId;

    private Instant debut;

    private Instant fin;

    @Enumerated(EnumType.STRING)
    private MotifRendezVous motif;

    @Enumerated(EnumType.STRING)
    private StatutRendezVous statut;

    private UUID creePar;

    private String creeParNom;

    private Instant creeLe;

    private Instant modifieLe;

    private Instant arriveLe;

    private Instant commenceLe;

    private Instant termineLe;

    private Instant absentLe;

    private Instant annuleLe;

    private UUID annulePar;

    private String annuleParNom;

    @Enumerated(EnumType.STRING)
    private CauseAnnulation causeAnnulation;

    @Version
    private long version;

    protected RendezVous() {
        // Pour JPA.
    }

    private RendezVous(Reservation reservation, Auteur auteur, Instant maintenant) {
        this.id = Identifiants.nouveau();
        this.patientId = Objects.requireNonNull(reservation.patientId(), "Le patient est obligatoire")
                .valeur();
        this.statut = StatutRendezVous.PLANIFIE;
        this.creePar = auteur.id();
        this.creeParNom = auteur.nom();
        this.creeLe = maintenant;
        appliquer(reservation, maintenant);
    }

    /**
     * Pose un rendez-vous PLANIFIE. Les horaires du cabinet et l'activité du praticien et du fauteuil
     * sont vérifiés par le service.
     */
    public static RendezVous planifier(Reservation reservation, Auteur auteur, Instant maintenant) {
        Objects.requireNonNull(reservation, "La réservation est obligatoire");
        Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        reservation.creneau().verifierOuvertALaReservation(maintenant);
        return new RendezVous(reservation, auteur, maintenant);
    }

    /**
     * Change le créneau, le praticien, le fauteuil ou le motif d'un rendez-vous PLANIFIE. Le patient ne
     * change pas.
     */
    public void deplacer(Reservation reservation, long versionLue, Instant maintenant) {
        Objects.requireNonNull(reservation, "La réservation est obligatoire");
        exiger(StatutRendezVous.PLANIFIE, versionLue);
        if (!reservation.patientId().valeur().equals(patientId)) {
            throw new RegleMetierException("AGENDA_PATIENT_INCHANGEABLE", "Un rendez-vous déplacé garde son patient.");
        }
        reservation.creneau().verifierOuvertALaReservation(maintenant);
        appliquer(reservation, maintenant);
    }

    /** PLANIFIE vers ANNULE. Le créneau est libéré. */
    public void annuler(CauseAnnulation cause, Auteur auteur, long versionLue, Instant maintenant) {
        exiger(StatutRendezVous.PLANIFIE, versionLue);
        Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        if (cause == null) {
            throw new RegleMetierException("AGENDA_CAUSE_INVALIDE", "La cause de l'annulation est obligatoire.");
        }
        if (auteur.id() == null) {
            throw new IllegalArgumentException("Une annulation exige un auteur identifié");
        }
        this.statut = StatutRendezVous.ANNULE;
        this.causeAnnulation = cause;
        this.annuleLe = maintenant;
        this.annulePar = auteur.id();
        this.annuleParNom = auteur.nom();
        this.modifieLe = maintenant;
    }

    /** PLANIFIE vers ARRIVE, au plus tôt deux heures avant le début. */
    public void marquerArrive(long versionLue, Instant maintenant) {
        exiger(StatutRendezVous.PLANIFIE, versionLue);
        if (maintenant.isBefore(debut.minus(AVANCE_ARRIVEE))) {
            throw new ConflitMetierException(
                    "AGENDA_ARRIVEE_PREMATUREE",
                    "L'arrivée s'enregistre au plus tôt deux heures avant l'heure du rendez-vous.");
        }
        this.statut = StatutRendezVous.ARRIVE;
        this.arriveLe = maintenant;
        this.modifieLe = maintenant;
    }

    /** PLANIFIE vers ABSENT, une fois l'heure de début passée. Le créneau est libéré. */
    public void marquerAbsent(long versionLue, Instant maintenant) {
        exiger(StatutRendezVous.PLANIFIE, versionLue);
        if (maintenant.isBefore(debut)) {
            throw new ConflitMetierException(
                    "AGENDA_ABSENCE_PREMATUREE", "Une absence s'enregistre une fois l'heure du rendez-vous passée.");
        }
        this.statut = StatutRendezVous.ABSENT;
        this.absentLe = maintenant;
        this.modifieLe = maintenant;
    }

    /** ARRIVE vers EN_COURS. */
    public void commencer(long versionLue, Instant maintenant) {
        exiger(StatutRendezVous.ARRIVE, versionLue);
        this.statut = StatutRendezVous.EN_COURS;
        this.commenceLe = maintenant;
        this.modifieLe = maintenant;
    }

    /** EN_COURS vers TERMINE. */
    public void terminer(long versionLue, Instant maintenant) {
        exiger(StatutRendezVous.EN_COURS, versionLue);
        this.statut = StatutRendezVous.TERMINE;
        this.termineLe = maintenant;
        this.modifieLe = maintenant;
    }

    private void exiger(StatutRendezVous attendu, long versionLue) {
        Versions.verifier(versionLue, version);
        if (statut != attendu) {
            throw new ConflitMetierException(
                    "AGENDA_TRANSITION_INTERDITE",
                    "Cette action n'est pas possible pour un rendez-vous " + libelle(statut) + ".");
        }
    }

    private static String libelle(StatutRendezVous statut) {
        return switch (statut) {
            case PLANIFIE -> "planifié";
            case ARRIVE -> "dont le patient est arrivé";
            case EN_COURS -> "en cours";
            case TERMINE -> "terminé";
            case ANNULE -> "annulé";
            case ABSENT -> "manqué";
        };
    }

    private void appliquer(Reservation reservation, Instant maintenant) {
        this.praticienId = Objects.requireNonNull(reservation.praticienId(), "Le praticien est obligatoire")
                .valeur();
        this.fauteuilId = Objects.requireNonNull(reservation.fauteuilId(), "Le fauteuil est obligatoire");
        if (reservation.motif() == null) {
            throw new RegleMetierException("AGENDA_MOTIF_INVALIDE", "Le motif est obligatoire.");
        }
        this.motif = reservation.motif();
        this.debut = reservation.creneau().debut();
        this.fin = reservation.creneau().fin();
        this.modifieLe = maintenant;
    }

    public RendezVousId rendezVousId() {
        return new RendezVousId(id);
    }

    public UUID id() {
        return id;
    }

    public PatientId patientId() {
        return new PatientId(patientId);
    }

    public PraticienId praticienId() {
        return new PraticienId(praticienId);
    }

    public UUID fauteuilId() {
        return fauteuilId;
    }

    public Creneau creneau() {
        return new Creneau(debut, fin);
    }

    public Instant debut() {
        return debut;
    }

    public Instant fin() {
        return fin;
    }

    public MotifRendezVous motif() {
        return motif;
    }

    public StatutRendezVous statut() {
        return statut;
    }

    public CauseAnnulation causeAnnulation() {
        return causeAnnulation;
    }

    public String annuleParNom() {
        return annuleParNom;
    }

    public Instant termineLe() {
        return termineLe;
    }

    public long version() {
        return version;
    }
}
