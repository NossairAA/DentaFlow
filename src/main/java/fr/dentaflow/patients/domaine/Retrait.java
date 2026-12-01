package fr.dentaflow.patients.domaine;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Retrait d'une entrée médicale saisie par erreur ou devenue caduque. L'entrée reste en base.
 *
 * @param retireLe instant du retrait
 * @param retirePar compte de l'auteur
 * @param retireParNom nom affiché de l'auteur, figé
 * @param motifRetrait motif obligatoire
 */
@Embeddable
public record Retrait(
        @Column(name = "retire_le") Instant retireLe,
        @Column(name = "retire_par") UUID retirePar,
        @Column(name = "retire_par_nom") String retireParNom,
        @Column(name = "motif_retrait") String motifRetrait) {

    static final int LONGUEUR_MAXIMALE_MOTIF = 200;

    public Retrait {
        Objects.requireNonNull(retireLe, "L'instant du retrait est obligatoire");
        Objects.requireNonNull(retirePar, "L'auteur du retrait est obligatoire");
        Objects.requireNonNull(retireParNom, "Le nom de l'auteur du retrait est obligatoire");
        Objects.requireNonNull(motifRetrait, "Le motif du retrait est obligatoire");
    }

    static Retrait par(Auteur auteur, String motif, Instant maintenant) {
        Auteur identifie = auteur.identifie();
        return new Retrait(
                maintenant,
                identifie.id(),
                identifie.nom(),
                Validation.texte(motif, LONGUEUR_MAXIMALE_MOTIF, "PATIENTS_MOTIF_INVALIDE", "Le motif du retrait"));
    }
}
