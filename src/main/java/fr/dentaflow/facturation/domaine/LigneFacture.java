package fr.dentaflow.facturation.domaine;

import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.Montant;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Acte recopié dans une facture, avec sa part prise en charge. Immuable comme la facture. */
@Entity
@Table(name = "ligne_facture")
@Immutable
public class LigneFacture {

    @Id
    private UUID id;

    private int ordre;

    private UUID acteRealiseId;

    private String code;

    private String libelle;

    private Integer numeroDent;

    private LocalDate dateActe;

    private BigDecimal montant;

    private BigDecimal baseRemboursement;

    private BigDecimal partPriseEnCharge;

    protected LigneFacture() {
        // Pour JPA.
    }

    static LigneFacture de(int ordre, ActeAFacturer acte, BigDecimal taux) {
        LigneFacture ligne = new LigneFacture();
        ligne.id = Identifiants.nouveau();
        ligne.ordre = ordre;
        ligne.acteRealiseId = acte.acteRealiseId();
        ligne.code = acte.code();
        ligne.libelle = acte.libelle();
        ligne.numeroDent = acte.numeroDent();
        ligne.dateActe = acte.dateActe();
        ligne.montant = acte.montant().valeur();
        ligne.baseRemboursement = acte.baseRemboursement().valeur();
        ligne.partPriseEnCharge = acte.baseRemboursement().multiplierPar(taux).valeur();
        return ligne;
    }

    public UUID id() {
        return id;
    }

    public int ordre() {
        return ordre;
    }

    public UUID acteRealiseId() {
        return acteRealiseId;
    }

    public String code() {
        return code;
    }

    public String libelle() {
        return libelle;
    }

    public Integer numeroDent() {
        return numeroDent;
    }

    public LocalDate dateActe() {
        return dateActe;
    }

    public Montant montant() {
        return Montant.de(montant);
    }

    public Montant baseRemboursement() {
        return Montant.de(baseRemboursement);
    }

    public Montant partPriseEnCharge() {
        return Montant.de(partPriseEnCharge);
    }
}
