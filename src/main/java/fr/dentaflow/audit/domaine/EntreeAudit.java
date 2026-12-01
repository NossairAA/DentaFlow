package fr.dentaflow.audit.domaine;

import fr.dentaflow.audit.Acteur;
import fr.dentaflow.audit.EvenementAudit;
import fr.dentaflow.audit.ResultatAudit;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Entrée du journal d'audit, immuable, chaînée à la précédente par une empreinte SHA-256 (ADR-0005).
 *
 * <p>L'empreinte porte sur le contenu canonique de l'entrée, qui inclut l'empreinte précédente.
 * Modifier, supprimer ou insérer une entrée en base rompt donc la chaîne à partir de ce point.
 *
 * <p>Le contenu canonique préfixe chaque champ par sa longueur, et note un champ absent par un
 * tiret : deux contenus différents ne peuvent pas produire la même suite de caractères.
 * L'horodatage est tronqué à la microseconde, la précision de PostgreSQL.
 */
public record EntreeAudit(
        long numero,
        UUID id,
        Instant horodatage,
        UUID utilisateurId,
        String nomAffiche,
        String role,
        String action,
        String typeRessource,
        UUID ressourceId,
        UUID patientId,
        ResultatAudit resultat,
        String motif,
        String adresseIp,
        String empreintePrecedente,
        String empreinte) {

    static final String VERSION_FORMAT = "v1";
    private static final String ABSENT = "-";
    private static final String EN_ATTENTE = "";
    private static final HexFormat HEXADECIMAL = HexFormat.of();

    public EntreeAudit {
        Objects.requireNonNull(id, "L'identifiant est obligatoire");
        Objects.requireNonNull(horodatage, "L'horodatage est obligatoire");
        Objects.requireNonNull(action, "L'action est obligatoire");
        Objects.requireNonNull(resultat, "Le résultat est obligatoire");
        Objects.requireNonNull(empreintePrecedente, "L'empreinte précédente est obligatoire");
        Objects.requireNonNull(empreinte, "L'empreinte est obligatoire");
        if (numero < 1) {
            throw new IllegalArgumentException("Le numéro d'une entrée commence à 1");
        }
    }

    /**
     * Crée l'entrée qui suit le maillon donné, avec son empreinte.
     *
     * @param adresseIp adresse IP retenue, celle de l'événement ou de la requête en cours
     */
    public static EntreeAudit suivante(
            Maillon precedent, UUID id, Instant maintenant, EvenementAudit evenement, String adresseIp) {
        Objects.requireNonNull(precedent, "Le maillon précédent est obligatoire");
        Objects.requireNonNull(evenement, "L'événement est obligatoire");
        Acteur acteur = evenement.acteur();
        EntreeAudit sansEmpreinte = new EntreeAudit(
                precedent.numero() + 1,
                id,
                maintenant.truncatedTo(ChronoUnit.MICROS),
                acteur == null ? null : acteur.id(),
                acteur == null ? null : acteur.nomAffiche(),
                acteur == null ? null : acteur.role(),
                evenement.action(),
                evenement.typeRessource(),
                evenement.ressourceId(),
                evenement.patientId(),
                evenement.resultat(),
                evenement.motif(),
                adresseIp,
                precedent.empreinte(),
                EN_ATTENTE);
        return sansEmpreinte.avecEmpreinte(sansEmpreinte.empreinteRecalculee());
    }

    /** Empreinte recalculée à partir du contenu, pour la créer ou vérifier la chaîne. */
    public String empreinteRecalculee() {
        String contenu = canonique(
                VERSION_FORMAT,
                numero,
                id,
                horodatage,
                utilisateurId,
                nomAffiche,
                role,
                action,
                typeRessource,
                ressourceId,
                patientId,
                resultat,
                motif,
                adresseIp,
                empreintePrecedente);
        return HEXADECIMAL.formatHex(sha256().digest(contenu.getBytes(StandardCharsets.UTF_8)));
    }

    public Maillon maillon() {
        return new Maillon(numero, empreinte);
    }

    private EntreeAudit avecEmpreinte(String calculee) {
        return new EntreeAudit(
                numero,
                id,
                horodatage,
                utilisateurId,
                nomAffiche,
                role,
                action,
                typeRessource,
                ressourceId,
                patientId,
                resultat,
                motif,
                adresseIp,
                empreintePrecedente,
                calculee);
    }

    static String canonique(Object... champs) {
        return Arrays.stream(champs)
                .map(champ -> {
                    if (champ == null) {
                        return ABSENT;
                    }
                    String texte = champ.toString();
                    return texte.length() + ":" + texte;
                })
                .collect(Collectors.joining("|"));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 est exigé de toute JVM", e);
        }
    }
}
