package fr.dentaflow.audit;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Fait à journaliser, construit par le module appelant.
 *
 * <pre>{@code
 * EvenementAudit.succes("COMPTE_CREE").par(administrateur).sur("COMPTE", compte.id())
 * EvenementAudit.echec("CONNEXION_ECHOUEE", "COMPTE_INCONNU").depuis(adresseIp)
 * }</pre>
 *
 * <p>Les codes (action, type de ressource, motif) sont en majuscules, par exemple {@code
 * CONNEXION_REUSSIE}. Sans adresse IP explicite, le journal lit celle de la requête HTTP en cours.
 *
 * @param action code de l'action, par exemple {@code DOSSIER_CONSULTE}
 * @param resultat succès ou échec
 * @param motif cause d'un échec, facultative
 * @param acteur utilisateur à l'origine de l'action, absent pour une tentative anonyme
 * @param typeRessource type de la ressource visée, par exemple {@code COMPTE}
 * @param ressourceId identifiant de la ressource visée
 * @param patientId patient concerné, pour un accès à une donnée de santé
 * @param adresseIp adresse IP de l'appelant
 */
public record EvenementAudit(
        String action,
        ResultatAudit resultat,
        String motif,
        Acteur acteur,
        String typeRessource,
        UUID ressourceId,
        UUID patientId,
        String adresseIp) {

    private static final Pattern FORMAT_ACTION = Pattern.compile("[A-Z][A-Z0-9_]{2,49}");
    private static final Pattern FORMAT_TYPE = Pattern.compile("[A-Z][A-Z0-9_]{1,29}");
    static final int LONGUEUR_MAXIMALE_IP = 45;

    public EvenementAudit {
        Objects.requireNonNull(resultat, "Le résultat est obligatoire");
        verifierCode(action, FORMAT_ACTION, "action");
        if (motif != null) {
            verifierCode(motif, FORMAT_ACTION, "motif");
        }
        if (typeRessource != null) {
            verifierCode(typeRessource, FORMAT_TYPE, "type de ressource");
        } else if (ressourceId != null) {
            throw new IllegalArgumentException("Une ressource identifiée doit avoir un type");
        }
        if (adresseIp != null && (adresseIp.isBlank() || adresseIp.length() > LONGUEUR_MAXIMALE_IP)) {
            throw new IllegalArgumentException("Adresse IP invalide pour l'audit");
        }
    }

    public static EvenementAudit succes(String action) {
        return new EvenementAudit(action, ResultatAudit.SUCCES, null, null, null, null, null, null);
    }

    public static EvenementAudit echec(String action, String motif) {
        Objects.requireNonNull(motif, "Le motif d'un échec est obligatoire");
        return new EvenementAudit(action, ResultatAudit.ECHEC, motif, null, null, null, null, null);
    }

    /** Précise la cause, par exemple le motif de fermeture d'une session. */
    public EvenementAudit avecMotif(String cause) {
        return new EvenementAudit(action, resultat, cause, acteur, typeRessource, ressourceId, patientId, adresseIp);
    }

    /** Ajoute l'utilisateur à l'origine de l'action. */
    public EvenementAudit par(Acteur auteur) {
        return new EvenementAudit(action, resultat, motif, auteur, typeRessource, ressourceId, patientId, adresseIp);
    }

    /** Ajoute la ressource visée. */
    public EvenementAudit sur(String type, UUID id) {
        return new EvenementAudit(action, resultat, motif, acteur, type, id, patientId, adresseIp);
    }

    /** Ajoute le patient concerné par un accès à une donnée de santé. */
    public EvenementAudit concernant(UUID patient) {
        return new EvenementAudit(action, resultat, motif, acteur, typeRessource, ressourceId, patient, adresseIp);
    }

    /** Fixe l'adresse IP, quand elle n'est pas celle de la requête HTTP en cours. */
    public EvenementAudit depuis(String ip) {
        return new EvenementAudit(action, resultat, motif, acteur, typeRessource, ressourceId, patientId, ip);
    }

    private static void verifierCode(String valeur, Pattern format, String nature) {
        if (valeur == null || !format.matcher(valeur).matches()) {
            throw new IllegalArgumentException("Code d'audit invalide pour " + nature + " : " + valeur);
        }
    }
}
