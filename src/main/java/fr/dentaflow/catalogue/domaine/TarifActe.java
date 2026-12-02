package fr.dentaflow.catalogue.domaine;

import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.Montant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Tarif d'un acte sur une période de validité, bornes incluses. Une fin absente signifie « sans date
 * de fin ». Le montant et la base de remboursement ne changent jamais : un nouveau prix est un nouveau
 * tarif. Seule la fin est posée, quand un tarif suivant est ajouté ou retiré.
 */
@Entity
@Table(name = "tarif_acte")
public class TarifActe {

    @Id
    private UUID id;

    @Column(precision = 10, scale = 2)
    private BigDecimal montant;

    @Column(precision = 10, scale = 2)
    private BigDecimal baseRemboursement;

    private LocalDate debutValidite;

    private LocalDate finValidite;

    private Instant creeLe;

    protected TarifActe() {
        // Pour JPA.
    }

    TarifActe(Montant montant, Montant baseRemboursement, LocalDate debutValidite, Instant maintenant) {
        this.id = Identifiants.nouveau();
        this.montant = montant.valeur();
        this.baseRemboursement = baseRemboursement.valeur();
        this.debutValidite = debutValidite;
        this.creeLe = maintenant;
    }

    /** Vrai si le tarif s'applique à cette date. */
    public boolean valableLe(LocalDate date) {
        return !date.isBefore(debutValidite) && (finValidite == null || !date.isAfter(finValidite));
    }

    /** Position du tarif par rapport à une date de référence, en général aujourd'hui. */
    public PeriodeTarif periodeAu(LocalDate date) {
        if (date.isBefore(debutValidite)) {
            return PeriodeTarif.A_VENIR;
        }
        return valableLe(date) ? PeriodeTarif.EN_VIGUEUR : PeriodeTarif.PASSE;
    }

    void terminerLe(LocalDate fin) {
        this.finValidite = fin;
    }

    public UUID id() {
        return id;
    }

    public Montant montant() {
        return Montant.de(montant);
    }

    public Montant baseRemboursement() {
        return Montant.de(baseRemboursement);
    }

    public LocalDate debutValidite() {
        return debutValidite;
    }

    public LocalDate finValidite() {
        return finValidite;
    }
}
