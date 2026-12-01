package fr.dentaflow.agenda.application;

import fr.dentaflow.commun.ConflitMetierException;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Traduit une violation de contrainte PostgreSQL du module en erreur métier.
 *
 * <p>Les contraintes d'exclusion sont la seule garantie contre la double réservation, y compris entre
 * deux transactions concurrentes. Le nom de la contrainte violée indique la ressource occupée.
 */
final class Contraintes {

    static final String CODE_CRENEAU = "AGENDA_CRENEAU_INDISPONIBLE";

    private record Conflit(String code, String message) {}

    private static final Map<String, Conflit> CONFLITS = Map.of(
            "ex_rendez_vous_praticien",
            new Conflit(CODE_CRENEAU, "Ce praticien a déjà un rendez-vous sur ce créneau."),
            "ex_rendez_vous_fauteuil",
            new Conflit(CODE_CRENEAU, "Ce fauteuil est déjà occupé sur ce créneau."),
            "ex_rendez_vous_patient",
            new Conflit(CODE_CRENEAU, "Ce patient a déjà un rendez-vous sur ce créneau."),
            "uq_praticien_utilisateur",
            new Conflit("AGENDA_PRATICIEN_EN_DOUBLE", "Ce compte est déjà rattaché à un praticien."),
            "uq_fauteuil_libelle",
            new Conflit("AGENDA_FAUTEUIL_EN_DOUBLE", "Un fauteuil porte déjà ce libellé."));

    private Contraintes() {}

    /** Exécute l'écriture et traduit une violation connue. Une violation inconnue remonte telle quelle. */
    static <T> T ecrire(Supplier<T> ecriture) {
        try {
            return ecriture.get();
        } catch (DataIntegrityViolationException erreur) {
            throw traduire(erreur).orElseThrow(() -> erreur);
        }
    }

    /** Cherche, dans la chaîne des causes, le nom d'une contrainte du module. */
    static Optional<ConflitMetierException> traduire(Throwable erreur) {
        for (Throwable cause = erreur; cause != null; cause = cause.getCause()) {
            String message = cause.getMessage();
            if (message == null) {
                continue;
            }
            for (Map.Entry<String, Conflit> entree : CONFLITS.entrySet()) {
                if (message.contains("\"" + entree.getKey() + "\"")) {
                    Conflit conflit = entree.getValue();
                    return Optional.of(new ConflitMetierException(conflit.code(), conflit.message()));
                }
            }
        }
        return Optional.empty();
    }
}
