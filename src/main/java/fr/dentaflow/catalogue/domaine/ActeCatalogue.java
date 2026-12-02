package fr.dentaflow.catalogue.domaine;

import fr.dentaflow.commun.Identifiants;
import fr.dentaflow.commun.Montant;
import fr.dentaflow.commun.RegleMetierException;
import fr.dentaflow.commun.RessourceIntrouvableException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Acte de la nomenclature fictive, inspirée de la CCAM, et l'historique de ses tarifs (ADR-0006).
 *
 * <p>Le code ne change jamais : les actes réalisés le recopient. Un acte ne se supprime pas, il se
 * désactive. Les tarifs se succèdent sans chevauchement ni trou. Aucune modification n'est
 * rétroactive :
 *
 * <ul>
 *   <li>le premier tarif commence au plus tôt aujourd'hui,
 *   <li>un tarif suivant commence au plus tôt demain, pour que le tarif du jour reste stable toute la
 *       journée,
 *   <li>seul le dernier tarif, s'il n'a pas commencé, peut être retiré.
 * </ul>
 */
@Entity
@Table(name = "acte_catalogue")
public class ActeCatalogue {

    public static final int LONGUEUR_MAXIMALE_LIBELLE = 120;
    private static final Pattern FORMAT_CODE = Pattern.compile("^[A-Z]{4}[0-9]{3}$");

    @Id
    private UUID id;

    private String code;

    private String libelle;

    private boolean porteSurDent;

    private boolean invasif;

    private boolean actif;

    private Instant creeLe;

    private Instant modifieLe;

    @Version
    private long version;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "acte_id", nullable = false, updatable = false)
    @OrderBy("debutValidite ASC")
    private List<TarifActe> tarifs = new ArrayList<>();

    protected ActeCatalogue() {
        // Pour JPA.
    }

    private ActeCatalogue(String code, Caracteristiques caracteristiques, Instant maintenant) {
        this.id = Identifiants.nouveau();
        this.code = normaliserCode(code);
        this.actif = true;
        this.creeLe = maintenant;
        decrire(caracteristiques, maintenant);
    }

    /**
     * Crée un acte actif et son premier tarif.
     *
     * @param aujourdhui date du jour dans le fuseau métier
     */
    public static ActeCatalogue creer(
            String code,
            Caracteristiques caracteristiques,
            NouveauTarif tarif,
            LocalDate aujourdhui,
            Instant maintenant) {
        ActeCatalogue acte = new ActeCatalogue(code, caracteristiques, maintenant);
        if (tarif.debutValidite().isBefore(aujourdhui)) {
            throw new RegleMetierException(
                    "CATALOGUE_TARIF_RETROACTIF", "Le premier tarif commence au plus tôt aujourd'hui.");
        }
        acte.tarifs.add(tarif.creer(maintenant));
        return acte;
    }

    /** Code d'acte saisi, sans espaces et en majuscules, ou erreur s'il n'a pas le format attendu. */
    public static String normaliserCode(String saisie) {
        String code = saisie == null ? "" : saisie.strip().toUpperCase(Locale.ROOT);
        if (!FORMAT_CODE.matcher(code).matches()) {
            throw new RegleMetierException(
                    "CATALOGUE_CODE_INVALIDE",
                    "Le code compte quatre lettres puis trois chiffres, par exemple DFCO001.");
        }
        return code;
    }

    /**
     * Change le libellé, les caractéristiques ou l'activité. Le code et les tarifs ne changent pas.
     *
     * @param versionLue version lue par l'administrateur avant sa saisie
     */
    public void modifier(Caracteristiques caracteristiques, boolean nouvelActif, long versionLue, Instant maintenant) {
        Versions.verifier(versionLue, version);
        decrire(caracteristiques, maintenant);
        this.actif = nouvelActif;
    }

    /**
     * Ajoute un tarif qui succède au dernier. Le tarif précédent se termine la veille.
     *
     * @throws RegleMetierException si le tarif commence avant demain ou pas après le dernier tarif
     */
    public TarifActe ajouterTarif(NouveauTarif tarif, long versionLue, LocalDate aujourdhui, Instant maintenant) {
        Versions.verifier(versionLue, version);
        LocalDate debut = tarif.debutValidite();
        if (!debut.isAfter(aujourdhui)) {
            throw new RegleMetierException(
                    "CATALOGUE_TARIF_RETROACTIF",
                    "Un nouveau tarif commence au plus tôt demain : le tarif du jour ne change pas.");
        }
        TarifActe dernier = dernierTarif();
        if (!debut.isAfter(dernier.debutValidite())) {
            throw new RegleMetierException(
                    "CATALOGUE_TARIF_ANTERIEUR", "Un nouveau tarif commence après le début du dernier tarif.");
        }
        dernier.terminerLe(debut.minusDays(1));
        TarifActe nouveau = tarif.creer(maintenant);
        tarifs.add(nouveau);
        this.modifieLe = maintenant;
        return nouveau;
    }

    /**
     * Retire le dernier tarif s'il n'a pas encore commencé. Le tarif précédent redevient sans date de
     * fin.
     *
     * @throws RegleMetierException si le tarif a commencé, n'est pas le dernier ou est le seul
     */
    public void retirerTarif(UUID tarifId, long versionLue, LocalDate aujourdhui, Instant maintenant) {
        Versions.verifier(versionLue, version);
        TarifActe tarif = tarifs.stream()
                .filter(candidat -> candidat.id().equals(tarifId))
                .findFirst()
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "CATALOGUE_TARIF_INTROUVABLE", "Ce tarif n'existe pas pour cet acte."));
        if (!tarif.debutValidite().isAfter(aujourdhui)) {
            throw new RegleMetierException(
                    "CATALOGUE_TARIF_COMMENCE", "Un tarif déjà en vigueur ou passé ne se retire pas.");
        }
        if (tarif != dernierTarif()) {
            throw new RegleMetierException(
                    "CATALOGUE_TARIF_NON_DERNIER", "Seul le dernier tarif prévu peut être retiré.");
        }
        if (tarifs.size() == 1) {
            throw new RegleMetierException("CATALOGUE_TARIF_UNIQUE", "Un acte garde toujours au moins un tarif.");
        }
        tarifs.remove(tarif);
        dernierTarif().terminerLe(null);
        this.modifieLe = maintenant;
    }

    /** Tarif applicable à cette date, vide avant le premier tarif. */
    public Optional<TarifActe> tarifValableLe(LocalDate date) {
        return tarifs.stream().filter(tarif -> tarif.valableLe(date)).findFirst();
    }

    private TarifActe dernierTarif() {
        return tarifs.getLast();
    }

    private void decrire(Caracteristiques caracteristiques, Instant maintenant) {
        String saisie = caracteristiques.libelle();
        String nettoye = saisie == null ? "" : saisie.strip().replaceAll("\\s+", " ");
        if (nettoye.isEmpty() || nettoye.length() > LONGUEUR_MAXIMALE_LIBELLE) {
            throw new RegleMetierException(
                    "CATALOGUE_LIBELLE_INVALIDE",
                    "Le libellé est obligatoire et ne dépasse pas " + LONGUEUR_MAXIMALE_LIBELLE + " caractères.");
        }
        this.libelle = nettoye;
        this.porteSurDent = caracteristiques.porteSurDent();
        this.invasif = caracteristiques.invasif();
        this.modifieLe = maintenant;
    }

    public UUID id() {
        return id;
    }

    public String code() {
        return code;
    }

    public String libelle() {
        return libelle;
    }

    public boolean porteSurDent() {
        return porteSurDent;
    }

    public boolean invasif() {
        return invasif;
    }

    public boolean actif() {
        return actif;
    }

    public long version() {
        return version;
    }

    /** Tarifs du plus ancien au plus récent. */
    public List<TarifActe> tarifs() {
        return Collections.unmodifiableList(tarifs);
    }

    /**
     * Ce qui décrit un acte, hors code et tarifs.
     *
     * @param porteSurDent vrai si l'acte exige un numéro de dent FDI
     * @param invasif vrai si l'acte exigera un consentement du patient
     */
    public record Caracteristiques(String libelle, boolean porteSurDent, boolean invasif) {}

    /** Prix d'un acte à partir d'une date. La base de remboursement fictive ne dépasse pas le montant. */
    public record NouveauTarif(Montant montant, Montant baseRemboursement, LocalDate debutValidite) {

        public NouveauTarif {
            if (montant == null || baseRemboursement == null || debutValidite == null) {
                throw new RegleMetierException(
                        "CATALOGUE_TARIF_INCOMPLET",
                        "Le montant, la base de remboursement et la date de début sont obligatoires.");
            }
            if (montant.estNegatif() || baseRemboursement.estNegatif()) {
                throw new RegleMetierException("CATALOGUE_MONTANT_INVALIDE", "Un montant ne peut pas être négatif.");
            }
            if (baseRemboursement.depasse(montant)) {
                throw new RegleMetierException(
                        "CATALOGUE_BASE_SUPERIEURE", "La base de remboursement ne dépasse pas le montant de l'acte.");
            }
        }

        TarifActe creer(Instant maintenant) {
            return new TarifActe(montant, baseRemboursement, debutValidite, maintenant);
        }
    }
}
