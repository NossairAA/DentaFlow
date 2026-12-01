package fr.dentaflow.agenda.web;

import fr.dentaflow.agenda.domaine.Praticien;
import fr.dentaflow.agenda.domaine.Specialite;
import java.util.UUID;

/** Praticien tel que l'API l'expose. */
record PraticienVue(UUID id, UUID utilisateurId, String nom, Specialite specialite, boolean actif, long version) {

    static PraticienVue de(Praticien praticien) {
        return new PraticienVue(
                praticien.id(),
                praticien.utilisateurId(),
                praticien.nom(),
                praticien.specialite(),
                praticien.actif(),
                praticien.version());
    }
}
