package fr.dentaflow.facturation.domaine;

import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.Montant;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Facture d'un rendez-vous terminé, émise à partir des actes à tarif figé (ADR-0006). Immuable :
 * lignes, montants, patient et numéro ne changent jamais, et la base refuse toute modification. Une
 * erreur se corrige par un avoir. L'état de règlement est calculé, jamais stocké (ADR-0007).
 *
 * <p>Un acte oublié, ajouté après la fin du rendez-vous, est facturé par une facture complémentaire.
 * Elle référence la facture initiale du rendez-vous, qui reste inchangée (ADR-0021).
 */
@Entity
@Table(name = "facture")
@Immutable
public class Facture {

    @Id
    private UUID id;

    private String numero;

    private UUID rendezVousId;

    private UUID factureOrigineId;

    private UUID patientId;

    private String patientNom;

    private String patientPrenom;

    private String nomNormalise;

    private String prenomNormalise;

    private UUID praticienId;

    private String praticienNom;

    private LocalDate dateSoin;

    private Instant emiseLe;

    private BigDecimal tauxPriseEnCharge;

    private BigDecimal montantTotal;

    private BigDecimal partPriseEnCharge;

    private BigDecimal partPatient;

    @OneToMany(
            cascade = {CascadeType.PERSIST, CascadeType.MERGE},
            fetch = FetchType.LAZY)
    @JoinColumn(name = "facture_id", nullable = false, updatable = false)
    @OrderBy("ordre")
    private List<LigneFacture> lignes = new ArrayList<>();

    protected Facture() {
        // Pour JPA.
    }

    /**
     * Émet la facture d'un rendez-vous. La part prise en charge est calculée par ligne, base de
     * remboursement fois taux arrondie au centime, puis additionnée (ADR-0020).
     *
     * @param numero numéro tiré du compteur, dans la même transaction
     * @param seance rendez-vous, patient et praticien, figés dans la facture
     * @param actes actes réalisés et non annulés, dans l'ordre d'enregistrement, au moins un
     * @param taux taux fictif de prise en charge, entre 0 et 1, recopié dans la facture
     */
    public static Facture emettre(
            String numero, Seance seance, List<ActeAFacturer> actes, BigDecimal taux, Instant emiseLe) {
        return creer(numero, seance, null, actes, taux, emiseLe);
    }

    /**
     * Émet une facture complémentaire pour des actes ajoutés après la fin du rendez-vous. Elle reprend
     * le patient, le praticien et la date du soin de la facture initiale, et la référence.
     *
     * @param initiale facture initiale du rendez-vous, jamais elle-même complémentaire
     * @param actes actes ajoutés et pas encore facturés, au moins un
     * @param taux taux fictif de prise en charge en vigueur à l'émission
     */
    public static Facture emettreComplement(
            String numero, Facture initiale, List<ActeAFacturer> actes, BigDecimal taux, Instant emiseLe) {
        Objects.requireNonNull(initiale, "La facture initiale est obligatoire");
        if (initiale.estComplementaire()) {
            throw new IllegalArgumentException("Une facture complémentaire complète la facture initiale");
        }
        Seance seance = new Seance(
                initiale.rendezVousId,
                initiale.patientId,
                initiale.patientNom,
                initiale.patientPrenom,
                initiale.praticienId,
                initiale.praticienNom,
                initiale.dateSoin);
        return creer(numero, seance, initiale.id, actes, taux, emiseLe);
    }

    private static Facture creer(
            String numero,
            Seance seance,
            UUID factureOrigineId,
            List<ActeAFacturer> actes,
            BigDecimal taux,
            Instant emiseLe) {
        Objects.requireNonNull(numero, "Le numéro est obligatoire");
        Objects.requireNonNull(seance, "La séance est obligatoire");
        Objects.requireNonNull(emiseLe, "L'instant d'émission est obligatoire");
        if (actes == null || actes.isEmpty()) {
            throw new IllegalArgumentException("Pas d'acte, pas de facture");
        }
        BigDecimal tauxFige = verifierTaux(taux);
        Facture facture = new Facture();
        facture.id = Identifiants.nouveau();
        facture.numero = numero;
        facture.rendezVousId = seance.rendezVousId();
        facture.factureOrigineId = factureOrigineId;
        facture.patientId = seance.patientId();
        facture.patientNom = seance.patientNom();
        facture.patientPrenom = seance.patientPrenom();
        facture.nomNormalise = Normalisation.normaliser(seance.patientNom());
        facture.prenomNormalise = Normalisation.normaliser(seance.patientPrenom());
        facture.praticienId = seance.praticienId();
        facture.praticienNom = seance.praticienNom();
        facture.dateSoin = seance.dateSoin();
        facture.emiseLe = emiseLe;
        facture.tauxPriseEnCharge = tauxFige;
        Montant total = Montant.ZERO;
        Montant priseEnCharge = Montant.ZERO;
        int ordre = 1;
        for (ActeAFacturer acte : actes) {
            LigneFacture ligne = LigneFacture.de(ordre++, acte, tauxFige);
            facture.lignes.add(ligne);
            total = total.plus(ligne.montant());
            priseEnCharge = priseEnCharge.plus(ligne.partPriseEnCharge());
        }
        facture.montantTotal = total.valeur();
        facture.partPriseEnCharge = priseEnCharge.valeur();
        facture.partPatient = total.moins(priseEnCharge).valeur();
        return facture;
    }

    private static BigDecimal verifierTaux(BigDecimal taux) {
        Objects.requireNonNull(taux, "Le taux de prise en charge est obligatoire");
        if (taux.signum() < 0 || taux.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Le taux de prise en charge est compris entre 0 et 1 : " + taux);
        }
        try {
            return taux.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException erreur) {
            throw new IllegalArgumentException("Le taux de prise en charge a au plus deux décimales : " + taux, erreur);
        }
    }

    /** Situation de règlement à partir des sommes des paiements et des avoirs de cette facture. */
    public Reglement reglement(Montant paiements, Montant avoirs) {
        return new Reglement(partPatient(), paiements, avoirs);
    }

    /**
     * Rendez-vous, patient et praticien recopiés dans la facture.
     *
     * @param dateSoin jour du rendez-vous, dans le fuseau métier
     */
    public record Seance(
            UUID rendezVousId,
            UUID patientId,
            String patientNom,
            String patientPrenom,
            UUID praticienId,
            String praticienNom,
            LocalDate dateSoin) {

        public Seance {
            Objects.requireNonNull(rendezVousId, "Le rendez-vous est obligatoire");
            Objects.requireNonNull(patientId, "Le patient est obligatoire");
            Objects.requireNonNull(patientNom, "Le nom du patient est obligatoire");
            Objects.requireNonNull(patientPrenom, "Le prénom du patient est obligatoire");
            Objects.requireNonNull(praticienId, "Le praticien est obligatoire");
            Objects.requireNonNull(praticienNom, "Le nom du praticien est obligatoire");
            Objects.requireNonNull(dateSoin, "La date du soin est obligatoire");
        }
    }

    public UUID id() {
        return id;
    }

    public String numero() {
        return numero;
    }

    public UUID rendezVousId() {
        return rendezVousId;
    }

    /** Facture initiale complétée par celle-ci, absente pour une facture initiale. */
    public UUID factureOrigineId() {
        return factureOrigineId;
    }

    public boolean estComplementaire() {
        return factureOrigineId != null;
    }

    public UUID patientId() {
        return patientId;
    }

    public String patientNom() {
        return patientNom;
    }

    public String patientPrenom() {
        return patientPrenom;
    }

    public UUID praticienId() {
        return praticienId;
    }

    public String praticienNom() {
        return praticienNom;
    }

    public LocalDate dateSoin() {
        return dateSoin;
    }

    public Instant emiseLe() {
        return emiseLe;
    }

    public BigDecimal tauxPriseEnCharge() {
        return tauxPriseEnCharge;
    }

    public Montant montantTotal() {
        return Montant.de(montantTotal);
    }

    public Montant partPriseEnCharge() {
        return Montant.de(partPriseEnCharge);
    }

    public Montant partPatient() {
        return Montant.de(partPatient);
    }

    public List<LigneFacture> lignes() {
        return Collections.unmodifiableList(lignes);
    }
}
