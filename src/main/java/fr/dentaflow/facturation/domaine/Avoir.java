package fr.dentaflow.facturation.domaine;

import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.RegleMetierException;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Avoir qui corrige une facture émise, numéroté avec son propre compteur. Immuable. Son montant est
 * plafonné au reste dû : un avoir total ramène le reste dû à zéro (ADR-0007, ADR-0020).
 */
@Entity
@Table(name = "avoir")
@Immutable
public class Avoir {

    static final int LONGUEUR_MINIMALE_MOTIF = 3;
    static final int LONGUEUR_MAXIMALE_MOTIF = 300;

    @Id
    private UUID id;

    private String numero;

    private UUID factureId;

    private BigDecimal montant;

    private String motif;

    private UUID auteurId;

    private String auteurNom;

    private Instant emisLe;

    protected Avoir() {
        // Pour JPA.
    }

    /** Émet un avoir. Le plafond au reste dû est contrôlé par {@link Reglement}, sous le verrou de la facture. */
    public static Avoir emettre(
            String numero, UUID factureId, Montant montant, String motif, Auteur auteur, Instant emisLe) {
        Objects.requireNonNull(numero, "Le numéro est obligatoire");
        Objects.requireNonNull(factureId, "La facture est obligatoire");
        Objects.requireNonNull(montant, "Le montant est obligatoire");
        Objects.requireNonNull(auteur, "L'auteur est obligatoire");
        Objects.requireNonNull(emisLe, "L'instant est obligatoire");
        Avoir avoir = new Avoir();
        avoir.id = Identifiants.nouveau();
        avoir.numero = numero;
        avoir.factureId = factureId;
        avoir.montant = montant.valeur();
        avoir.motif = motif(motif);
        avoir.auteurId = auteur.id();
        avoir.auteurNom = auteur.nom();
        avoir.emisLe = emisLe;
        return avoir;
    }

    /** Motif obligatoire, de 3 à 300 caractères, sans espaces autour. */
    public static String motif(String saisie) {
        String texte = saisie == null ? "" : saisie.strip();
        if (texte.length() < LONGUEUR_MINIMALE_MOTIF || texte.length() > LONGUEUR_MAXIMALE_MOTIF) {
            throw new RegleMetierException("FACTURATION_MOTIF_INVALIDE", "Le motif compte de 3 à 300 caractères.");
        }
        return texte;
    }

    public UUID id() {
        return id;
    }

    public String numero() {
        return numero;
    }

    public UUID factureId() {
        return factureId;
    }

    public Montant montant() {
        return Montant.de(montant);
    }

    public String motif() {
        return motif;
    }

    public UUID auteurId() {
        return auteurId;
    }

    public String auteurNom() {
        return auteurNom;
    }

    public Instant emisLe() {
        return emisLe;
    }
}
