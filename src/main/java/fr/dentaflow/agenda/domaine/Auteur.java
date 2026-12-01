package fr.dentaflow.agenda.domaine;

import java.util.Objects;
import java.util.UUID;

/**
 * Auteur d'une prise ou d'une annulation. Son nom affiché est figé, comme dans le journal d'audit,
 * pour que l'agenda reste lisible sans lire le module {@code identite}.
 *
 * @param id compte de l'auteur, absent pour un rendez-vous de démonstration créé au démarrage
 * @param nom nom affiché au moment de l'action
 */
public record Auteur(UUID id, String nom) {

    static final int LONGUEUR_MAXIMALE_NOM = 100;
    private static final Auteur DEMONSTRATION = new Auteur(null, "Données de démonstration");

    public Auteur {
        Objects.requireNonNull(nom, "Le nom de l'auteur est obligatoire");
        if (nom.isBlank() || nom.length() > LONGUEUR_MAXIMALE_NOM) {
            throw new IllegalArgumentException("Nom d'auteur invalide");
        }
    }

    public static Auteur demonstration() {
        return DEMONSTRATION;
    }
}
