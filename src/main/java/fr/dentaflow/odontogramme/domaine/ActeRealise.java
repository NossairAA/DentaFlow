package fr.dentaflow.odontogramme.domaine;

import fr.dentaflow.commun.ConflitMetierException;
import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.RegleMetierException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Acte réalisé pendant un rendez-vous, au tarif figé lu dans le catalogue le jour de l'acte
 * (ADR-0006). Jamais modifié : une erreur se corrige par un acte d'annulation, enregistré par
 * l'auteur de l'acte, qui le référence. La base refuse toute modification et toute suppression.
 *
 * <p>Un acte oublié pendant la séance s'ajoute après la fin du rendez-vous, avec un motif : il est
 * alors facturé par une facture complémentaire (ADR-0021).
 */
@Entity
@Table(name = "acte_realise")
@Immutable
public class ActeRealise {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    private NatureActe nature;

    private UUID patientId;

    private UUID rendezVousId;

    private UUID praticienId;

    private Integer numeroDent;

    private String faces;

    private String code;

    private String libelle;

    private boolean invasif;

    private BigDecimal montant;

    private BigDecimal baseRemboursement;

    private LocalDate dateActe;

    private UUID acteAnnuleId;

    private String motifAnnulation;

    private String motifAjout;

    private UUID auteurId;

    private String auteurNom;

    private Instant enregistreLe;

    protected ActeRealise() {
        // Pour JPA.
    }

    /**
     * Enregistre un acte réalisé, au tarif lu dans le catalogue.
     *
     * @param dent dent concernée, obligatoire si l'acte porte sur une dent, interdite sinon
     * @param faces faces normalisées par {@link Faces}, réservées à un acte qui porte sur une dent
     */
    public static ActeRealise realiser(
            Seance seance,
            TarifFige tarif,
            NumeroDent dent,
            String faces,
            Auteur auteur,
            LocalDate date,
            Instant maintenant) {
        if (tarif.porteSurDent() && dent == null) {
            throw new RegleMetierException(
                    "ODONTOGRAMME_DENT_OBLIGATOIRE", "Cet acte porte sur une dent : indiquez son numéro.");
        }
        if (!tarif.porteSurDent() && (dent != null || faces != null)) {
            throw new RegleMetierException(
                    "ODONTOGRAMME_DENT_INATTENDUE", "Cet acte ne porte pas sur une dent : n'indiquez ni dent ni face.");
        }
        ActeRealise acte = new ActeRealise();
        acte.id = Identifiants.nouveau();
        acte.nature = NatureActe.REALISE;
        acte.patientId = Objects.requireNonNull(seance.patientId(), "Le patient est obligatoire");
        acte.rendezVousId = Objects.requireNonNull(seance.rendezVousId(), "Le rendez-vous est obligatoire");
        acte.praticienId = Objects.requireNonNull(seance.praticienId(), "Le praticien est obligatoire");
        acte.numeroDent = dent == null ? null : dent.valeur();
        acte.faces = faces;
        acte.code = tarif.code();
        acte.libelle = tarif.libelle();
        acte.invasif = tarif.invasif();
        acte.montant = tarif.montant().valeur();
        acte.baseRemboursement = tarif.baseRemboursement().valeur();
        acte.dateActe = Objects.requireNonNull(date, "La date est obligatoire");
        acte.auteurId = auteur.id();
        acte.auteurNom = auteur.nom();
        acte.enregistreLe = maintenant;
        return acte;
    }

    /**
     * Ajoute un acte oublié pendant un rendez-vous terminé, au tarif du catalogue du jour du soin. Le
     * motif explique l'oubli et reste visible dans l'historique (ADR-0021).
     *
     * @param dateSoin jour du rendez-vous, qui devient le jour de l'acte
     * @param motif motif obligatoire de l'ajout, de 3 à 300 caractères
     */
    public static ActeRealise ajouterApresSeance(
            Seance seance,
            TarifFige tarif,
            NumeroDent dent,
            String faces,
            String motif,
            Auteur auteur,
            LocalDate dateSoin,
            Instant maintenant) {
        String motifVerifie = Textes.motif(motif);
        ActeRealise acte = realiser(seance, tarif, dent, faces, auteur, dateSoin, maintenant);
        acte.motifAjout = motifVerifie;
        return acte;
    }

    /**
     * Acte d'annulation de cet acte. Il recopie l'acte annulé, qui reste inchangé.
     *
     * @throws RegleMetierException si l'acte est lui-même une annulation ou si l'auteur n'est pas
     *     celui de l'acte
     */
    public ActeRealise annuler(Auteur auteur, String motif, LocalDate date, Instant maintenant) {
        if (nature != NatureActe.REALISE) {
            throw new ConflitMetierException(
                    "ODONTOGRAMME_ANNULATION_NON_ANNULABLE", "Un acte d'annulation ne s'annule pas.");
        }
        if (!auteurId.equals(auteur.id())) {
            throw new RegleMetierException(
                    "ODONTOGRAMME_ANNULATION_AUTRE_AUTEUR", "Seul l'auteur d'un acte peut l'annuler.");
        }
        ActeRealise annulation = new ActeRealise();
        annulation.id = Identifiants.nouveau();
        annulation.nature = NatureActe.ANNULATION;
        annulation.patientId = patientId;
        annulation.rendezVousId = rendezVousId;
        annulation.praticienId = praticienId;
        annulation.numeroDent = numeroDent;
        annulation.faces = faces;
        annulation.code = code;
        annulation.libelle = libelle;
        annulation.invasif = invasif;
        annulation.montant = montant;
        annulation.baseRemboursement = baseRemboursement;
        annulation.dateActe = Objects.requireNonNull(date, "La date est obligatoire");
        annulation.acteAnnuleId = id;
        annulation.motifAnnulation = Textes.motif(motif);
        annulation.auteurId = auteur.id();
        annulation.auteurNom = auteur.nom();
        annulation.enregistreLe = maintenant;
        return annulation;
    }

    /**
     * Ce que l'acte réalisé recopie du rendez-vous.
     *
     * @param patientId patient reçu
     * @param rendezVousId rendez-vous EN_COURS, ou TERMINE pour un acte ajouté après la séance
     * @param praticienId praticien du rendez-vous
     */
    public record Seance(UUID patientId, UUID rendezVousId, UUID praticienId) {}

    /** Ce que l'acte réalisé recopie du catalogue, figé au jour de l'acte. */
    public record TarifFige(
            String code,
            String libelle,
            boolean porteSurDent,
            boolean invasif,
            Montant montant,
            Montant baseRemboursement) {}

    public UUID id() {
        return id;
    }

    public NatureActe nature() {
        return nature;
    }

    public UUID patientId() {
        return patientId;
    }

    public UUID rendezVousId() {
        return rendezVousId;
    }

    public UUID praticienId() {
        return praticienId;
    }

    public NumeroDent dent() {
        return NumeroDent.ou(numeroDent);
    }

    public String faces() {
        return faces;
    }

    public String code() {
        return code;
    }

    public String libelle() {
        return libelle;
    }

    public boolean invasif() {
        return invasif;
    }

    public Montant montant() {
        return Montant.de(montant);
    }

    public Montant baseRemboursement() {
        return Montant.de(baseRemboursement);
    }

    public LocalDate dateActe() {
        return dateActe;
    }

    public UUID acteAnnuleId() {
        return acteAnnuleId;
    }

    public String motifAnnulation() {
        return motifAnnulation;
    }

    /** Motif de l'ajout après la séance, absent pour un acte enregistré pendant la séance. */
    public String motifAjout() {
        return motifAjout;
    }

    public boolean ajouteApresSeance() {
        return motifAjout != null;
    }

    public UUID auteurId() {
        return auteurId;
    }

    public String auteurNom() {
        return auteurNom;
    }

    public Instant enregistreLe() {
        return enregistreLe;
    }
}
