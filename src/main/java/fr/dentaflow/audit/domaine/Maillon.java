package fr.dentaflow.audit.domaine;

import java.util.Objects;

/**
 * Position et empreinte de la dernière entrée de la chaîne, à laquelle la suivante se rattache.
 *
 * @param numero rang de l'entrée, 0 pour l'origine d'une chaîne vide
 * @param empreinte empreinte SHA-256 de l'entrée, en hexadécimal minuscule
 */
public record Maillon(long numero, String empreinte) {

    /** Origine de la chaîne : la première entrée se rattache à une empreinte nulle. */
    public static final Maillon ORIGINE = new Maillon(0, "0".repeat(64));

    public Maillon {
        Objects.requireNonNull(empreinte, "L'empreinte est obligatoire");
        if (numero < 0) {
            throw new IllegalArgumentException("Le numéro d'un maillon est positif");
        }
    }
}
