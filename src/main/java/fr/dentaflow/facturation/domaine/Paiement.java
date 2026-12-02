package fr.dentaflow.facturation.domaine;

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
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.hibernate.annotations.Immutable;

/**
 * Paiement partiel ou total d'une facture par le patient. Immuable. La clé d'idempotence fournie par
 * le client est unique en base : un même paiement envoyé deux fois n'est enregistré qu'une fois
 * (ADR-0007).
 */
@Entity
@Table(name = "paiement")
@Immutable
public class Paiement {

    private static final Pattern FORMAT_CLE = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    @Id
    private UUID id;

    private UUID factureId;

    private BigDecimal montant;

    @Enumerated(EnumType.STRING)
    private ModePaiement mode;

    private String cleIdempotence;

    private UUID auteurId;

    private String auteurNom;

    private Instant recuLe;

    protected Paiement() {
        // Pour JPA.
    }

    /**
     * Enregistre un paiement. Le plafond au reste dû est contrôlé par {@link Reglement}, sous le verrou
     * de la facture.
     *
     * @param cle clé d'idempotence, de 8 à 64 lettres, chiffres, tirets ou soulignés
     */
    public static Paiement recevoir(
            UUID factureId, Montant montant, ModePaiement mode, String cle, Auteur auteur, Instant recuLe) {
        Objects.requireNonNull(factureId, "La facture est obligatoire");
        Objects.requireNonNull(montant, "Le montant est obligatoire");
        Objects.requireNonNull(mode, "Le mode de paiement est obligatoire");
        Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        Objects.requireNonNull(recuLe, "L'instant est obligatoire");
        verifierCle(cle);
        Paiement paiement = new Paiement();
        paiement.id = Identifiants.nouveau();
        paiement.factureId = factureId;
        paiement.montant = montant.valeur();
        paiement.mode = mode;
        paiement.cleIdempotence = cle;
        paiement.auteurId = auteur.id();
        paiement.auteurNom = auteur.nom();
        paiement.recuLe = recuLe;
        return paiement;
    }

    /** Refuse une clé d'idempotence absente ou mal formée. */
    public static void verifierCle(String cle) {
        if (cle == null || !FORMAT_CLE.matcher(cle).matches()) {
            throw new RegleMetierException(
                    "FACTURATION_CLE_IDEMPOTENCE_INVALIDE",
                    "L'en-tête Idempotency-Key compte de 8 à 64 lettres, chiffres, tirets ou soulignés.");
        }
    }

    /** Vrai si la demande rejouée est la même que celle qui a créé ce paiement. */
    public boolean correspondA(UUID facture, Montant montantDemande, ModePaiement modeDemande) {
        return factureId.equals(facture) && montant().equals(montantDemande) && mode == modeDemande;
    }

    public UUID id() {
        return id;
    }

    public UUID factureId() {
        return factureId;
    }

    public Montant montant() {
        return Montant.de(montant);
    }

    public ModePaiement mode() {
        return mode;
    }

    public String cleIdempotence() {
        return cleIdempotence;
    }

    public UUID auteurId() {
        return auteurId;
    }

    public String auteurNom() {
        return auteurNom;
    }

    public Instant recuLe() {
        return recuLe;
    }
}
