package fr.dentaflow.agenda.domaine;

import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.RegleMetierException;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.text.Normalizer;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * Fauteuil de soins. Son libellé est unique, sans tenir compte des accents ni des majuscules.
 *
 * <p>Un fauteuil ne se supprime pas, il se désactive. Un fauteuil inactif ne reçoit plus de
 * rendez-vous.
 */
@Entity
@Table(name = "fauteuil")
public class Fauteuil {

    public static final int LONGUEUR_MAXIMALE_LIBELLE = 40;

    @Id
    private UUID id;

    private String libelle;

    private String libelleNormalise;

    private boolean actif;

    private Instant creeLe;

    private Instant modifieLe;

    @Version
    private long version;

    protected Fauteuil() {
        // Pour JPA.
    }

    private Fauteuil(String libelle, Instant maintenant) {
        this.id = Identifiants.nouveau();
        this.actif = true;
        this.creeLe = maintenant;
        nommer(libelle, maintenant);
    }

    public static Fauteuil creer(String libelle, Instant maintenant) {
        return new Fauteuil(libelle, maintenant);
    }

    /**
     * Change le libellé et l'activité.
     *
     * @param versionLue version lue par l'administrateur avant sa saisie
     */
    public void modifier(String nouveauLibelle, boolean nouvelActif, long versionLue, Instant maintenant) {
        Versions.verifier(versionLue, version);
        nommer(nouveauLibelle, maintenant);
        this.actif = nouvelActif;
    }

    private void nommer(String saisie, Instant maintenant) {
        String nettoye = saisie == null ? "" : saisie.strip().replaceAll("\\s+", " ");
        if (nettoye.isEmpty() || nettoye.length() > LONGUEUR_MAXIMALE_LIBELLE) {
            throw new RegleMetierException(
                    "AGENDA_LIBELLE_INVALIDE",
                    "Le libellé est obligatoire et ne dépasse pas " + LONGUEUR_MAXIMALE_LIBELLE + " caractères.");
        }
        this.libelle = nettoye;
        this.libelleNormalise = normaliser(nettoye);
        this.modifieLe = maintenant;
    }

    /** Minuscules sans accents, pour comparer deux libellés. */
    public static String normaliser(String libelle) {
        return Normalizer.normalize(libelle.strip().replaceAll("\\s+", " "), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    public UUID id() {
        return id;
    }

    public String libelle() {
        return libelle;
    }

    public String libelleNormalise() {
        return libelleNormalise;
    }

    public boolean actif() {
        return actif;
    }

    public long version() {
        return version;
    }
}
